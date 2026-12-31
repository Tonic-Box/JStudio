package com.tonic.deobfuscation.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A string constant that looks encrypted or encoded. */
@Getter
@RequiredArgsConstructor
public final class SuspiciousString
{

    private final int constantPoolIndex;
    private final String value;
    private final double suspicionScore;
}
