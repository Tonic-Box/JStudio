package com.tonic.service.vm.heap.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** One write to a field of an object or an element of an array. The values are those of the VM. */
@Getter
@AllArgsConstructor
public final class HeapWrite
{

    private final String target;
    private final Object oldValue;
    private final Object newValue;
    private final long instruction;
    private final HeapLocation location;
}
