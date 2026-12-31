package com.tonic.service.debug;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A local variable of a method, the way it can be read at one instruction. */
@Getter
@RequiredArgsConstructor
public final class LocalSlot
{
    private final int slot;
    private final String name;
    private final String descriptor;
    /** The bytecode offset of the instruction that first gives it a value, or -1 for a parameter. */
    private final int assignedAt;
}
