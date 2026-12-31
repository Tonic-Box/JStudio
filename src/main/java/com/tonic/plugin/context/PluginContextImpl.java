package com.tonic.plugin.context;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.analyses.AnalysisApiImpl;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.LiveApi;
import com.tonic.plugin.api.PluginConfig;
import com.tonic.plugin.api.PluginContext;
import com.tonic.plugin.api.PluginLogger;
import com.tonic.plugin.api.ProjectApi;
import com.tonic.plugin.api.RefactorApi;
import com.tonic.plugin.api.ScriptApi;
import com.tonic.plugin.api.VmDebugApi;
import com.tonic.plugin.api.YabrAccess;
import com.tonic.plugin.result.ResultCollector;
import com.tonic.yabr.parser.ClassPool;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** The PluginContext of one plugin; its project APIs follow the project it is given to look at. */
public final class PluginContextImpl implements PluginContext
{

    private final Supplier<ProjectModel> project;
    private final PluginLogger logger;
    private final PluginConfig config;
    private final File exportDir;
    private final ResultCollector results;
    private final VmDebugApi vmDebug = new VmDebugApiImpl();
    private final LiveApi live = new LiveApiImpl();
    private final ScriptApi script;
    private final RefactorApi refactor;
    private final Map<String, Object> environment = new ConcurrentHashMap<>();
    private ProjectApis apis;

    /**
     * Creates a context.
     *
     * @param pluginId the id stamped on the plugin's findings
     * @param project gives the project to work on, or null while there is none
     * @param logger the plugin's logger
     * @param config the plugin's settings
     * @param exportDir the directory the plugin may write to, or null for none
     */
    public PluginContextImpl(String pluginId, Supplier<ProjectModel> project, PluginLogger logger, PluginConfig config, File exportDir)
    {
        this.project = project;
        this.logger = logger;
        this.config = config;
        this.exportDir = exportDir;
        this.results = new ResultCollector(pluginId);
        this.refactor = new RefactorApiImpl(project);
        this.script = new ScriptApiImpl(pluginId, project);
    }

    private synchronized ProjectApis apis()
    {
        ProjectModel current = project.get();
        if (apis == null || apis.project != current)
        {
            apis = new ProjectApis(current);
        }
        return apis;
    }

    @Override
    public PluginLogger getLogger()
    {
        return logger;
    }

    @Override
    public PluginConfig getConfig()
    {
        return config;
    }

    @Override
    public ProjectApi getProject()
    {
        return apis().access;
    }

    @Override
    public AnalysisApi getAnalysis()
    {
        return apis().analysis;
    }

    @Override
    public YabrAccess getYabr()
    {
        return apis().yabr;
    }

    @Override
    public VmDebugApi getVmDebug()
    {
        return vmDebug;
    }

    @Override
    public LiveApi getLive()
    {
        return live;
    }

    @Override
    public ScriptApi getScript()
    {
        return script;
    }

    @Override
    public RefactorApi getRefactor()
    {
        return refactor;
    }

    @Override
    public ResultCollector getResults()
    {
        return results;
    }

    @Override
    public Map<String, Object> getEnvironment()
    {
        return new HashMap<>(environment);
    }

    @Override
    public void setEnvironmentValue(String key, Object value)
    {
        environment.put(key, value);
    }

    @Override
    public File getExportDir()
    {
        return exportDir;
    }

    private static final class ProjectApis
    {
        private final ProjectModel project;
        private final ProjectApi access;
        private final AnalysisApi analysis;
        private final YabrAccess yabr;

        private ProjectApis(ProjectModel project)
        {
            this.project = project;
            ProjectModel shown = project != null ? project : empty();
            this.access = new ProjectApiImpl(shown);
            this.analysis = new AnalysisApiImpl(shown);
            this.yabr = new YabrAccessImpl(shown);
        }

        private static ProjectModel empty()
        {
            ProjectModel empty = new ProjectModel();
            empty.setClassPool(new ClassPool());
            return empty;
        }
    }
}
