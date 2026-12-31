package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Getter;

/** What traced methods did since the last message of this kind. A call that ends has begun in this message or an earlier one. */
@Getter
public final class TracedCalls
{
    private final List<CallStart> starts;
    private final List<CallEnd> ends;
    /** How many calls were not reported because there were more in a second than was asked for. */
    private final int leftOut;

    /**
     * Creates a report.
     *
     * @param starts the calls that have begun
     * @param ends the calls that have ended
     * @param leftOut how many calls are not reported
     */
    public TracedCalls(List<CallStart> starts, List<CallEnd> ends, int leftOut)
    {
        this.starts = List.copyOf(starts);
        this.ends = List.copyOf(ends);
        this.leftOut = leftOut;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.list(starts, CallStart::write).list(ends, CallEnd::write).i32(leftOut);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static TracedCalls read(WireReader from) throws IOException
    {
        return new TracedCalls(from.list(CallStart::read), from.list(CallEnd::read), from.i32());
    }
}
