package com.tonic.plugin.api;

import com.tonic.plugin.result.ResultCollector;

import java.io.File;
import java.util.Map;

/** What a plugin gets from JStudio: its logger, settings and results plus the project, analysis, bytecode, VM, live and refactor APIs. The project, analysis and bytecode APIs belong to the project that is open when they are asked for, so ask again after another project was opened. */
public interface PluginContext
{

    /**
     * Returns the plugin's logger.
     *
     * @return the logger, which writes to the Console panel, or in a headless run to standard error
     */
    PluginLogger getLogger();

    /**
     * Returns the plugin's configuration.
     *
     * @return the settings in ~/.jstudio/plugins, in the properties file named after the plugin id, as they were when the plugin was started, and over them those given with -P on the command line
     */
    PluginConfig getConfig();

    /**
     * Returns the project API of the open project, or of an empty project when none is open.
     *
     * @return the project API, never null
     */
    ProjectApi getProject();

    /**
     * Returns the analysis API of the open project, or of an empty project when none is open.
     *
     * @return the analysis API, never null
     */
    AnalysisApi getAnalysis();

    /**
     * Returns direct access to the YABR bytecode model of the open project, or of an empty project when none is open.
     *
     * @return the bytecode access, never null
     */
    YabrAccess getYabr();

    /**
     * Returns the bytecode VM debugging API.
     *
     * @return the API, the same one for the plugin's lifetime
     */
    VmDebugApi getVmDebug();

    /**
     * Returns the API for the attached live JVM.
     *
     * @return the API, the same one for the plugin's lifetime
     */
    LiveApi getLive();

    /**
     * Returns the script-running API.
     *
     * @return the API, the same one for the plugin's lifetime
     */
    ScriptApi getScript();

    /**
     * Returns the refactoring API.
     *
     * @return the API, the same one for the plugin's lifetime
     */
    RefactorApi getRefactor();

    /**
     * Returns the collector for this plugin's findings.
     *
     * @return the collector, the same one for the plugin's lifetime
     */
    ResultCollector getResults();

    /**
     * Returns the plugin's environment values.
     *
     * @return a copy; changes to it do not write back
     */
    Map<String, Object> getEnvironment();

    /**
     * Stores a value in the plugin's environment, replacing any earlier value for the key.
     *
     * @param key the entry's name, not null
     * @param value the value to store, not null
     */
    void setEnvironmentValue(String key, Object value);

    /**
     * Returns the directory the plugin may write output to.
     *
     * @return in the GUI the export folder under the plugin's directory in ~/.jstudio/plugins, which may not exist yet; in the CLI the export directory given on the command line, or null when none was given
     */
    File getExportDir();
}
