package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** The end of a call of a traced method. */
@Getter
public final class CallEnd
{
    private final long number;
    /** How long the call took, traced calls it made included. */
    private final long nanos;
    /** The binary name of the class of the exception that ended the call, or an empty string if the method returned. */
    private final String thrown;
    /** What the method returned, or the message of the exception. */
    private final String value;

    /**
     * Creates the end of a call.
     *
     * @param number the number of the call
     * @param nanos how long it took
     * @param thrown the class of the exception that ended it, or an empty string
     * @param value what the method returned, or the message of the exception
     */
    public CallEnd(long number, long nanos, String thrown, String value)
    {
        this.number = number;
        this.nanos = nanos;
        this.thrown = thrown;
        this.value = value;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i64(number).i64(nanos).string(thrown).string(value);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static CallEnd read(WireReader from) throws IOException
    {
        return new CallEnd(from.i64(), from.i64(), from.string(), from.string());
    }
}
