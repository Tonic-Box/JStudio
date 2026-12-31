package com.tonic.cli.engine;

import com.tonic.cli.output.ErrorLog;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.Plugin;
import com.tonic.plugin.api.PluginContext;
import com.tonic.plugin.api.PluginInfo;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptSyntaxException;
import com.tonic.script.run.ScriptOutcome;
import com.tonic.script.run.ScriptProgram;
import com.tonic.script.run.ScriptRun;
import com.tonic.script.store.Script;
import com.tonic.script.store.ScriptStore;
import com.tonic.service.LogLevel;
import java.io.File;
import java.io.IOException;

/** A script run as a plugin over the whole project, named after its file. */
final class ScriptPlugin implements Plugin
{

    private final String name;
    private final ScriptProgram program;
    private PluginContext context;
    private ProjectModel project;

    ScriptPlugin(File file) throws IOException
    {
        this.name = file.getName();
        Script script = ScriptStore.load(file.toPath());
        try
        {
            this.program = script.getLanguage().compile(script.getContent());
        }
        catch (ScriptSyntaxException e)
        {
            throw new IOException(e.getMessage(), e);
        }
    }

    @Override
    public PluginInfo getInfo()
    {
        return PluginInfo.builder().id(name).name(name).version("1.0").description("Script").build();
    }

    void setProject(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public void init(PluginContext context)
    {
        this.context = context;
    }

    @Override
    public void execute()
    {
        run();
    }

    /**
     * Runs the script.
     *
     * @return how it ended
     * @throws IllegalStateException if it failed
     */
    ScriptOutcome run()
    {
        ScriptOutcome outcome = ScriptRun.builder().program(program).project(project).console(new ScriptConsole(ScriptPlugin::write)).pluginContext(context).build().run();
        if (outcome.getEnding() != ScriptOutcome.Ending.FINISHED)
        {
            throw new IllegalStateException(outcome.getFailure() != null ? outcome.getFailure() : outcome.toString());
        }
        return outcome;
    }

    private static void write(LogLevel level, String message)
    {
        if (level == LogLevel.INFO)
        {
            System.out.println(message);
        }
        else
        {
            ErrorLog.write(level, message);
        }
    }
}
