package com.tonic.live.value;

/** Thrown when text the user typed is not a value of the type that is needed. */
public class ValueParseException extends Exception
{

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the text, for the user
     */
    public ValueParseException(String message)
    {
        super(message);
    }
}
