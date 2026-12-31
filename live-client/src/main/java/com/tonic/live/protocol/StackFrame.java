package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** One frame of a thread's live stack: declaring class (internal name), method, source file, and line. */
@Getter
public final class StackFrame
{
    private final String declaringClass;
    private final String method;
    private final String file;
    private final int line;

    /**
     * Creates a frame.
     *
     * @param declaringClass the declaring class's internal name
     * @param method the method name
     * @param file the source file name
     * @param line the source line number
     */
    public StackFrame(String declaringClass, String method, String file, int line)
    {
        this.declaringClass = declaringClass;
        this.method = method;
        this.file = file;
        this.line = line;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(declaringClass).string(method).string(file).i32(line);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static StackFrame read(WireReader from) throws IOException
    {
        return new StackFrame(from.string(), from.string(), from.string(), from.i32());
    }
}
