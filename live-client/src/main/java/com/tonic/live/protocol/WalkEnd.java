package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** Why a walk through the target's heap ended, which tells whether its results are complete. */
@Getter
public enum WalkEnd
{
    /** Everything that can be reached was looked at. */
    COMPLETE(""),
    /** As many results were found as were asked for. */
    RESULT_LIMIT("more exist"),
    /** As many objects were looked at as were allowed. */
    OBJECT_LIMIT("incomplete: too many objects"),
    /** The walk took too long. */
    TIME_LIMIT("incomplete: it took too long");

    /** What to tell the user, empty for a complete walk. */
    private final String note;

    WalkEnd(String note)
    {
        this.note = note;
    }

    /**
     * Writes the value.
     *
     * @param to receives it
     */
    public void write(WireWriter to)
    {
        to.i32(ordinal());
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the value
     * @throws IOException if the message ends too early or holds none
     */
    public static WalkEnd read(WireReader from) throws IOException
    {
        int ordinal = from.i32();
        if (ordinal < 0 || ordinal >= values().length)
        {
            throw new IOException("Unknown end of a heap walk: " + ordinal);
        }
        return values()[ordinal];
    }
}
