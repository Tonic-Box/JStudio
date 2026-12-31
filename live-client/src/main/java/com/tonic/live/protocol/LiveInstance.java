package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** A live instance of a class in the target JVM, identified by a handle the agent holds as a weak reference. */
@Getter
public final class LiveInstance
{
    private final long handleId;
    private final String label;

    /**
     * Creates an instance entry.
     *
     * @param handleId the agent's handle for the object
     * @param label the object's display label
     */
    public LiveInstance(long handleId, String label)
    {
        this.handleId = handleId;
        this.label = label;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i64(handleId).string(label);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static LiveInstance read(WireReader from) throws IOException
    {
        return new LiveInstance(from.i64(), from.string());
    }
}
