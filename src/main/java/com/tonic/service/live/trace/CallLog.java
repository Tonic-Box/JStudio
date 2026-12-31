package com.tonic.service.live.trace;

import com.tonic.live.protocol.CallEnd;
import com.tonic.live.protocol.CallStart;
import com.tonic.live.protocol.TracedCalls;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The last calls of traced methods. Any thread may use it. */
public final class CallLog
{
    private static final int CAPACITY = 20_000;

    private final Map<Long, TracedCall> calls = new LinkedHashMap<>();
    private long total;
    private long leftOut;

    /**
     * Takes what traced methods did.
     *
     * @param reported the calls that began and ended
     */
    public synchronized void add(TracedCalls reported)
    {
        for (CallStart start : reported.getStarts())
        {
            calls.put(start.getNumber(), new TracedCall(start.getNumber(), start, null));
        }
        for (CallEnd end : reported.getEnds())
        {
            calls.computeIfPresent(end.getNumber(), (number, call) -> new TracedCall(number, call.getStart(), end));
        }
        Iterator<TracedCall> oldest = calls.values().iterator();
        for (int surplus = calls.size() - CAPACITY; surplus > 0; surplus--)
        {
            oldest.next();
            oldest.remove();
        }
        total += reported.getStarts().size();
        leftOut += reported.getLeftOut();
    }

    /** Forgets every call. */
    public synchronized void clear()
    {
        calls.clear();
        total = 0;
        leftOut = 0;
    }

    /** @return the calls that are kept, in the order they began */
    public synchronized List<TracedCall> getCalls()
    {
        return new ArrayList<>(calls.values());
    }

    /**
     * Counts the calls since the log was cleared.
     *
     * @return how many were reported, those that are not kept included
     */
    public synchronized long getTotal()
    {
        return total;
    }

    /**
     * Counts the calls since the log was cleared that were not reported.
     *
     * @return how many there were too many in a second
     */
    public synchronized long getLeftOut()
    {
        return leftOut;
    }
}
