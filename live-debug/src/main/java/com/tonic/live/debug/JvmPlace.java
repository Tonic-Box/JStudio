package com.tonic.live.debug;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** An instruction of a method, under the names the JVM knows. */
@Getter
@EqualsAndHashCode
@RequiredArgsConstructor
public final class JvmPlace
{
    /** The binary name of the class, with dots. */
    private final String className;
    private final String methodName;
    private final String descriptor;
    private final int offset;
}
