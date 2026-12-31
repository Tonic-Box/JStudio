package com.tonic.script.run;

import com.tonic.event.events.ScriptConsoleEvent;
import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptSyntaxException;
import com.tonic.script.store.Script;
import com.tonic.service.LogLevel;
import com.tonic.service.ProjectService;
import com.tonic.service.live.LiveProject;
import java.util.function.Consumer;

/** Compiles and runs a script once and tells a listener what happens. */
public final class ScriptLaunch
{

    private final String name;
    private final ScriptLanguage language;
    private final String content;
    private final ScriptTarget target;
    private final boolean confined;
    private final Object source;
    private final Consumer<ScriptConsoleEvent> listener;
    private boolean stopped;
    private ScriptRun run;

    /**
     * Prepares the launch.
     *
     * @param script the script as it is now
     * @param target the code its handlers are called for
     * @param confined whether the helpers write files only below the export directory, for scripts the user has not seen
     * @param source who runs the script
     * @param listener told what happens, on the threads it happens on
     */
    public ScriptLaunch(Script script, ScriptTarget target, boolean confined, Object source, Consumer<ScriptConsoleEvent> listener)
    {
        this.name = script.getName();
        this.language = script.getLanguage();
        this.content = script.getContent();
        this.target = target;
        this.confined = confined;
        this.source = source;
        this.listener = listener;
    }

    /**
     * Compiles and runs the script and waits for its end.
     *
     * @param project the project
     * @param live the attached program, or null for none
     * @return how it ended; a script that does not compile has failed
     */
    public ScriptOutcome run(ProjectModel project, LiveProject live)
    {
        Runnable stopping = this::stop;
        listener.accept(ScriptConsoleEvent.started(source, "Running " + name + " (" + language + ") for " + target, stopping));
        ScriptOutcome outcome = compileAndRun(project, live);
        if (outcome.getFailure() != null)
        {
            write(LogLevel.ERROR, outcome.getFailure());
        }
        listener.accept(ScriptConsoleEvent.ended(source, outcome, stopping));
        return outcome;
    }

    private ScriptOutcome compileAndRun(ProjectModel project, LiveProject live)
    {
        ScriptProgram program;
        try
        {
            program = language.compile(content);
        }
        catch (ScriptSyntaxException e)
        {
            return ScriptOutcome.failed(e.getMessage());
        }
        ProjectService.ProgressCallback progress = (current, total, message) -> listener.accept(ScriptConsoleEvent.progress(source, "Class " + current + " of " + total + ": " + message));
        ScriptRun prepared = ScriptRun.builder().program(program).target(target).project(project).live(live).console(new ScriptConsole(this::write)).progress(progress).confined(confined).build();
        synchronized (this)
        {
            if (stopped)
            {
                return ScriptOutcome.stopped();
            }
            run = prepared;
        }
        return prepared.run();
    }

    private void write(LogLevel level, String message)
    {
        listener.accept(ScriptConsoleEvent.message(source, level, message));
    }

    /** Asks the script to stop, whether it is still being compiled or runs already. */
    public synchronized void stop()
    {
        stopped = true;
        if (run != null)
        {
            run.stop();
        }
    }
}
