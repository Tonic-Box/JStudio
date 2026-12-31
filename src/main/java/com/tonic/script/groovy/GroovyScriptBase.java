package com.tonic.script.groovy;

import com.tonic.script.engine.ScriptConsole;
import groovy.lang.Script;

/** What every Groovy script can call without naming an object: messages go to the script console. */
public abstract class GroovyScriptBase extends Script
{

    private final StringBuilder line = new StringBuilder();
    private ScriptConsole console;

    void writeTo(ScriptConsole target)
    {
        console = target;
    }

    void endLine()
    {
        if (line.length() > 0)
        {
            println("");
        }
    }

    /**
     * Writes a message.
     *
     * @param message the message
     */
    public void log(Object message)
    {
        console.info(String.valueOf(message));
    }

    /**
     * Writes a warning.
     *
     * @param message the message
     */
    public void warn(Object message)
    {
        console.warn(String.valueOf(message));
    }

    /**
     * Writes an error.
     *
     * @param message the message
     */
    public void error(Object message)
    {
        console.error(String.valueOf(message));
    }

    @Override
    public void print(Object value)
    {
        line.append(value);
    }

    @Override
    public void println()
    {
        println("");
    }

    @Override
    public void println(Object value)
    {
        String text = line.append(value).toString();
        line.setLength(0);
        console.info(text);
    }

    @Override
    public void printf(String format, Object value)
    {
        print(value instanceof Object[] ? String.format(format, (Object[]) value) : String.format(format, value));
    }

    @Override
    public void printf(String format, Object[] values)
    {
        print(String.format(format, values));
    }
}
