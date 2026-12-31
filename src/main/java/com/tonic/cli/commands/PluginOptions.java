package com.tonic.cli.commands;

import com.tonic.cli.engine.ExecutionConfig;
import com.tonic.cli.engine.ExecutionResult;
import com.tonic.plugin.api.TransformerPlugin.TransformScope;
import picocli.CommandLine.ArgGroup;
import picocli.CommandLine.Option;

import java.io.File;
import java.util.List;
import java.util.Map;

/** The options that choose the plugins of a headless run and what they are given. */
final class PluginOptions
{

    @ArgGroup(multiplicity = "1")
    private Source source;

    @Option(names = {"-P", "--property"}, paramLabel = "<key=value>", description = "Setting for the plugins, over those in ~/.jstudio/plugins/<plugin id>.properties")
    private Map<String, String> properties = Map.of();

    @Option(names = {"-c", "--class"}, paramLabel = "<pattern>", description = "Only classes the pattern names; for transformer plugins, which decide how it matches")
    private List<String> classPatterns = List.of();

    @Option(names = {"-m", "--method"}, paramLabel = "<pattern>", description = "Only methods the pattern names; for transformer plugins, which decide how it matches")
    private List<String> methodPatterns = List.of();

    @Option(names = {"--dry-run"}, description = "Show what transformer plugins would do without doing it")
    private boolean dryRun;

    @Option(names = {"-v", "--verbose"}, description = "Log debug messages, and stack traces of failures")
    private boolean verbose;

    @Option(names = {"-q", "--quiet"}, description = "Print only the result and failures")
    private boolean quiet;

    private static final class Source
    {
        @Option(names = {"-p", "--plugin"}, required = true, description = "Plugin jar or script")
        private File plugin;

        @Option(names = {"-d", "--plugin-dir"}, required = true, description = "Directory of plugin jars and scripts, run in the order of their names")
        private File directory;
    }

    ExecutionConfig.ExecutionConfigBuilder configFor(File target)
    {
        TransformScope scope = new TransformScope(classPatterns, methodPatterns, dryRun);
        return ExecutionConfig.builder().target(target).plugin(source.plugin).pluginDir(source.directory).scope(scope).properties(properties).verbose(verbose);
    }

    /**
     * Tells on standard error how a run went, or in quiet mode only that it failed.
     *
     * @param result the outcome
     */
    void report(ExecutionResult result)
    {
        String run = result.getTarget() + " (" + result.getDurationMs() + "ms)";
        if (!result.isSuccess())
        {
            System.err.println("Failed: " + run + "\n" + result.getErrorMessage());
        }
        else
        {
            status("Done: " + run + ", findings: " + result.getFindings().size());
        }
    }

    /**
     * Prints a line on standard error, unless in quiet mode.
     *
     * @param line the text
     */
    void status(String line)
    {
        if (!quiet)
        {
            System.err.println(line);
        }
    }
}
