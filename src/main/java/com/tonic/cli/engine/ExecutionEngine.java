package com.tonic.cli.engine;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.output.ErrorLog;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalyzerPlugin;
import com.tonic.plugin.api.AnalyzerPlugin.AnalysisResult;
import com.tonic.plugin.api.AnalyzerPlugin.AnalysisScope;
import com.tonic.plugin.api.Plugin;
import com.tonic.plugin.api.PluginContext;
import com.tonic.plugin.api.PluginInfo;
import com.tonic.plugin.api.TransformerPlugin;
import com.tonic.plugin.api.TransformerPlugin.TransformResult;
import com.tonic.plugin.api.TransformerPlugin.TransformScope;
import com.tonic.plugin.context.MapPluginConfig;
import com.tonic.plugin.context.PluginContextImpl;
import com.tonic.plugin.context.PluginLoggerImpl;
import com.tonic.service.ProjectService;
import com.tonic.service.run.ProjectFolderExporter;
import com.tonic.util.Failures;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs plugins over one target for the command line. */
public final class ExecutionEngine
{

    private ExecutionEngine()
    {
    }

    /**
     * Loads the target and the plugins, runs every plugin, and exports the classes when all went well and an export directory is set.
     *
     * @param config what to load, run and export
     * @return the outcome, with the failures of plugins
     * @throws InvalidInputException if the target or the plugins cannot be loaded, or the plugins cannot keep to the scope
     */
    public static ExecutionResult execute(ExecutionConfig config) throws InvalidInputException
    {
        long start = System.nanoTime();
        try (PluginSet plugins = PluginSet.load(config.getPlugin() != null ? config.getPlugin() : config.getPluginDir()))
        {
            requireScopeKept(plugins.getPlugins(), config.getScope());
            ProjectModel project = loadTarget(config);
            ExecutionResult.ExecutionResultBuilder result = ExecutionResult.builder().target(config.getTarget());
            List<String> errors = new ArrayList<>(plugins.getProblems());
            List<String> summaries = new ArrayList<>();
            for (Plugin plugin : plugins.getPlugins())
            {
                PluginInfo info = plugin.getInfo();
                PluginContext context = contextFor(info, project, config);
                if (plugin instanceof ScriptPlugin)
                {
                    ((ScriptPlugin) plugin).setProject(project);
                }
                try
                {
                    plugin.init(context);
                    summaries.add(info.getName() + ": " + run(plugin, config.getScope()));
                }
                catch (Throwable failure)
                {
                    errors.add(info.getName() + ": " + Failures.describe(failure));
                    if (config.isVerbose())
                    {
                        failure.printStackTrace();
                    }
                }
                result.findings(context.getResults().getFindings());
            }
            if (errors.isEmpty() && config.getExportDir() != null)
            {
                Map<String, String> failures = ProjectFolderExporter.export(project, config.getExportDir(), ProjectService.ProgressCallback.NONE);
                failures.forEach((className, reason) -> errors.add(className + " was not exported: " + reason));
            }
            int methods = project.getUserClasses().stream().mapToInt(entry -> entry.getMethods().size()).sum();
            return result.classCount(project.getClassCount()).methodCount(methods).durationMs((System.nanoTime() - start) / 1_000_000).summary(String.join("\n", summaries)).errors(errors).build();
        }
    }

    private static ProjectModel loadTarget(ExecutionConfig config) throws InvalidInputException
    {
        try
        {
            ProjectModel project = ProjectService.getInstance().read(config.getTarget(), ProjectService.ProgressCallback.NONE);
            return config.isPublishProject() ? ProjectService.getInstance().makeCurrent(project) : project;
        }
        catch (IOException | RuntimeException e)
        {
            throw new InvalidInputException(config.getTarget() + " could not be read: " + Failures.describe(e));
        }
    }

    private static PluginContext contextFor(PluginInfo info, ProjectModel project, ExecutionConfig config)
    {
        PluginLoggerImpl logger = new PluginLoggerImpl(info.getName(), ErrorLog::write, config.isVerbose());
        return new PluginContextImpl(info.getId(), () -> project, logger, MapPluginConfig.load(info.getId(), config.getProperties()), config.getExportDir());
    }

    private static void requireScopeKept(List<Plugin> plugins, TransformScope scope) throws InvalidInputException
    {
        if (!scope.isDryRun() && scope.getTargetClasses().isEmpty() && scope.getTargetMethods().isEmpty())
        {
            return;
        }
        for (Plugin plugin : plugins)
        {
            if (!(plugin instanceof TransformerPlugin))
            {
                throw new InvalidInputException("A dry run and class or method patterns only work with transformer plugins, and " + plugin.getInfo().getName() + " is none");
            }
        }
    }

    private static String run(Plugin plugin, TransformScope scope)
    {
        if (plugin instanceof TransformerPlugin)
        {
            TransformResult result = ((TransformerPlugin) plugin).transform(scope);
            requireSuccess(result.isSuccess(), result.getSummary());
            StringBuilder summary = new StringBuilder(result.getSummary());
            result.getActions().forEach(action -> summary.append("\n  ").append(action.getType()).append(' ').append(action.getTarget()).append(": ").append(action.getDescription()));
            return summary.toString();
        }
        if (plugin instanceof AnalyzerPlugin)
        {
            AnalysisResult result = ((AnalyzerPlugin) plugin).analyze(AnalysisScope.PROJECT);
            requireSuccess(result.isSuccess(), result.getSummary());
            return result.getSummary();
        }
        if (plugin instanceof ScriptPlugin)
        {
            return ((ScriptPlugin) plugin).run().toString();
        }
        plugin.execute();
        return "done";
    }

    private static void requireSuccess(boolean success, String reason)
    {
        if (!success)
        {
            throw new IllegalStateException(reason);
        }
    }
}
