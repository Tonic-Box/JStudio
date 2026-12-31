package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

/** A call of a traced method that has begun. */
@Getter
@Builder
public final class CallStart
{
    /** Tells the calls of a session apart. */
    private final long number;
    /** The target's clock, in milliseconds since 1970. */
    private final long time;
    /** How many traced calls of the same thread had not ended yet. */
    private final int depth;
    private final String thread;
    /** The binary name of the class that declares the method, with dots. */
    private final String className;
    private final String methodName;
    private final String descriptor;
    /** What the method was given, as text. */
    private final List<String> arguments;

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i64(number).i64(time).i32(depth).string(thread).string(className).string(methodName).string(descriptor).list(arguments, (argument, item) -> item.string(argument));
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static CallStart read(WireReader from) throws IOException
    {
        return new CallStart(from.i64(), from.i64(), from.i32(), from.string(), from.string(), from.string(), from.string(), from.list(WireReader::string));
    }
}
