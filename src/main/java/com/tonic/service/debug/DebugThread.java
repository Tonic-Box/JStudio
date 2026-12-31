package com.tonic.service.debug;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A thread of a stopped program. */
@Getter
@RequiredArgsConstructor
public final class DebugThread
{
    private final long id;
    private final String name;

    @Override
    public String toString()
    {
        return name;
    }
}
