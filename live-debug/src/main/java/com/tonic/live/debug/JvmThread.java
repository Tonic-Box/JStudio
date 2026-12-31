package com.tonic.live.debug;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A thread of the JVM that is suspended and can be looked into. */
@Getter
@RequiredArgsConstructor
public final class JvmThread
{
    private final long id;
    private final String name;
}
