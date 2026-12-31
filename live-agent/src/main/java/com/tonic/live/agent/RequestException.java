package com.tonic.live.agent;

import com.tonic.live.value.ValueParseException;

/** Thrown when a request cannot be carried out for a reason the user should read as it is. */
final class RequestException extends Exception
{

    RequestException(String message)
    {
        super(message);
    }

    /** Turns any failure of a request into what the user reads. */
    static String describe(Throwable failure)
    {
        if (failure instanceof RequestException || failure instanceof ValueParseException)
        {
            return failure.getMessage();
        }
        Throwable cause = failure.getCause();
        return failure + (cause == null ? "" : " (" + cause + ")");
    }
}
