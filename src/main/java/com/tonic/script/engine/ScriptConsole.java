package com.tonic.script.engine;

import com.tonic.service.LogLevel;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

/** Where a script writes its messages. */
public final class ScriptConsole
{

    private final BiConsumer<LogLevel, String> lines;
    private final AtomicInteger errors = new AtomicInteger();

    /**
     * Creates a console.
     *
     * @param lines takes each message, without a line break at its end; called on the script's thread
     */
    public ScriptConsole(BiConsumer<LogLevel, String> lines)
    {
        this.lines = lines;
    }

    /**
     * Writes a message.
     *
     * @param message the message
     */
    public void info(String message)
    {
        lines.accept(LogLevel.INFO, message);
    }

    /**
     * Writes a warning.
     *
     * @param message the message
     */
    public void warn(String message)
    {
        lines.accept(LogLevel.WARN, message);
    }

    /**
     * Writes an error.
     *
     * @param message the message
     */
    public void error(String message)
    {
        errors.incrementAndGet();
        lines.accept(LogLevel.ERROR, message);
    }
}
