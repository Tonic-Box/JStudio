package com.tonic.script.engine;

import lombok.Getter;

/** A failure in a script: raised by the script itself, or by what it called. */
@Getter
public final class ScriptException extends RuntimeException
{

    private final int line;
    private final ScriptValue value;

    /**
     * Creates a failure whose place is not known yet.
     *
     * @param message what went wrong
     */
    public ScriptException(String message)
    {
        this(message, 0, null, null);
    }

    /**
     * Creates a failure.
     *
     * @param message what went wrong
     * @param line the 1-based line of the script, or 0 when unknown
     * @param value the value the script threw, or null
     * @param cause the failure underneath, or null
     */
    public ScriptException(String message, int line, ScriptValue value, Throwable cause)
    {
        super(message, cause);
        this.line = line;
        this.value = value;
    }

    /**
     * Describes the failure with its place.
     *
     * @return the message, after the line where that is known
     */
    public String describe()
    {
        return line > 0 ? "Line " + line + ": " + getMessage() : getMessage();
    }
}
