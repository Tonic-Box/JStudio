package com.tonic.plugin.context;

import com.tonic.plugin.api.PluginLogger;
import com.tonic.service.LogLevel;
import com.tonic.util.Failures;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.function.BiConsumer;

/** A PluginLogger that hands every message on, marked with the plugin's name. */
public final class PluginLoggerImpl implements PluginLogger
{

    private final String pluginName;
    private final BiConsumer<LogLevel, String> log;
    private final boolean debugEnabled;

    /**
     * Creates a logger.
     *
     * @param pluginName the name put in front of every message
     * @param log takes the messages
     * @param debugEnabled whether to hand on debug messages, and stack traces of failures
     */
    public PluginLoggerImpl(String pluginName, BiConsumer<LogLevel, String> log, boolean debugEnabled)
    {
        this.pluginName = pluginName;
        this.log = log;
        this.debugEnabled = debugEnabled;
    }

    private void write(LogLevel level, String message)
    {
        log.accept(level, "[" + pluginName + "] " + message);
    }

    @Override
    public void info(String message)
    {
        write(LogLevel.INFO, message);
    }

    @Override
    public void info(String format, Object... args)
    {
        info(String.format(format, args));
    }

    @Override
    public void warn(String message)
    {
        write(LogLevel.WARN, message);
    }

    @Override
    public void warn(String format, Object... args)
    {
        warn(String.format(format, args));
    }

    @Override
    public void error(String message)
    {
        write(LogLevel.ERROR, message);
    }

    @Override
    public void error(String format, Object... args)
    {
        error(String.format(format, args));
    }

    @Override
    public void error(String message, Throwable throwable)
    {
        StringWriter text = new StringWriter().append(message).append(" - ").append(Failures.describe(throwable));
        if (debugEnabled)
        {
            throwable.printStackTrace(new PrintWriter(text.append(System.lineSeparator()), true));
        }
        error(text.toString());
    }

    @Override
    public void debug(String message)
    {
        if (debugEnabled)
        {
            write(LogLevel.DEBUG, message);
        }
    }

    @Override
    public void debug(String format, Object... args)
    {
        if (debugEnabled)
        {
            debug(String.format(format, args));
        }
    }

    @Override
    public void progress(String message, int current, int total)
    {
        long percent = total > 0 ? current * 100L / total : 0;
        info(message + ": " + current + "/" + total + " (" + percent + "%)");
    }

    @Override
    public boolean isDebugEnabled()
    {
        return debugEnabled;
    }
}
