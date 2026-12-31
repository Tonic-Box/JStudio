package com.tonic.service.recording;

import lombok.Getter;

/** How often something happened in a recording, and how much it took. */
@Getter
public final class Tally
{

    private final String name;
    private long count;
    /** The bytes or nanoseconds of all of them, or how many there were when only that was recorded. */
    private long weight;

    Tally(String name)
    {
        this.name = name;
    }

    void add(long amount)
    {
        count++;
        weight += amount;
    }
}
