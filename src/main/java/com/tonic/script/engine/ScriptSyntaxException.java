package com.tonic.script.engine;

import java.util.List;

/** The mistakes that keep a script from being run. */
public final class ScriptSyntaxException extends Exception
{

    /**
     * Creates the exception.
     *
     * @param problems one text for each mistake, each naming its line
     */
    public ScriptSyntaxException(List<String> problems)
    {
        super(String.join("\n", problems));
    }
}
