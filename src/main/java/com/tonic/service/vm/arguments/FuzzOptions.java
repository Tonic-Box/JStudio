package com.tonic.service.vm.arguments;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** Which values are tried for what is fuzzed: random ones, those at the edges of the type, and null. */
@Getter
@AllArgsConstructor
public final class FuzzOptions
{

    private final int iterations;
    private final boolean edgeCases;
    private final boolean nulls;
    private final boolean random;
}
