package com.tonic.event.events;

import com.tonic.event.Event;
import com.tonic.script.run.ScriptOutcome;
import com.tonic.service.LogLevel;
import lombok.Getter;

/** One thing that happened in the run of a script, for the consoles that show it. */
@Getter
public final class ScriptConsoleEvent extends Event
{

    private final Kind kind;
    private final LogLevel level;
    private final String text;
    private final Runnable stop;
    private final ScriptOutcome outcome;

    /** What can happen in a run. */
    public enum Kind
    {
        STARTED, PROGRESS, MESSAGE, ENDED
    }

    private ScriptConsoleEvent(Object source, Kind kind, LogLevel level, String text, Runnable stop, ScriptOutcome outcome)
    {
        super(source);
        this.kind = kind;
        this.level = level;
        this.text = text;
        this.stop = stop;
        this.outcome = outcome;
    }

    /**
     * Creates the event for the start of a run.
     *
     * @param source who runs the script
     * @param text what is run
     * @param stop asks the run to stop
     * @return the event
     */
    public static ScriptConsoleEvent started(Object source, String text, Runnable stop)
    {
        return new ScriptConsoleEvent(source, Kind.STARTED, LogLevel.INFO, text, stop, null);
    }

    /**
     * Creates the event for a run that went on to the next class.
     *
     * @param source who runs the script
     * @param text how far it is
     * @return the event
     */
    public static ScriptConsoleEvent progress(Object source, String text)
    {
        return new ScriptConsoleEvent(source, Kind.PROGRESS, LogLevel.INFO, text, null, null);
    }

    /**
     * Creates the event for a message of the script.
     *
     * @param source who runs the script
     * @param level how serious it is
     * @param text the message
     * @return the event
     */
    public static ScriptConsoleEvent message(Object source, LogLevel level, String text)
    {
        return new ScriptConsoleEvent(source, Kind.MESSAGE, level, text, null, null);
    }

    /**
     * Creates the event for the end of a run.
     *
     * @param source who runs the script
     * @param outcome how it ended
     * @param stop what its start was announced with
     * @return the event
     */
    public static ScriptConsoleEvent ended(Object source, ScriptOutcome outcome, Runnable stop)
    {
        return new ScriptConsoleEvent(source, Kind.ENDED, LogLevel.INFO, outcome.toString(), stop, outcome);
    }
}
