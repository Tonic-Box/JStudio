package com.tonic.plugin.context;

import com.tonic.plugin.api.PluginContext;
import groovy.lang.Binding;

/** The variables every Groovy script finds: a plugin context and its parts by short names. */
public final class ScriptVariables
{

    private ScriptVariables()
    {
    }

    /**
     * Sets the variables.
     *
     * @param binding the binding of the script or shell
     * @param context the context to take them from
     */
    public static void bind(Binding binding, PluginContext context)
    {
        binding.setVariable("context", context);
        binding.setVariable("project", context.getProject());
        binding.setVariable("analysis", context.getAnalysis());
        binding.setVariable("yabr", context.getYabr());
        binding.setVariable("results", context.getResults());
        binding.setVariable("log", context.getLogger());
        binding.setVariable("config", context.getConfig());
        binding.setVariable("exportDir", context.getExportDir());
    }
}
