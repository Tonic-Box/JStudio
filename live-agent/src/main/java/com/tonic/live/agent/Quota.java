package com.tonic.live.agent;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Lets something happen so many times in a second. Threads that use it at the same moment may get a few more. */
final class Quota
{
    private final AtomicLong second = new AtomicLong();
    private final AtomicInteger used = new AtomicInteger();

    boolean take(long now, int most)
    {
        if (second.getAndSet(now) != now)
        {
            used.set(0);
        }
        return used.get() < most && used.incrementAndGet() <= most;
    }
}
