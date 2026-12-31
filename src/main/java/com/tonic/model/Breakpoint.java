package com.tonic.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** An instruction before which a debugged program stops. */
@Getter
@EqualsAndHashCode
@RequiredArgsConstructor
public final class Breakpoint
{
    private final CodePlace place;
    /** Whether the program stops here; a disabled breakpoint is only kept for later. */
    private final boolean enabled;
}
