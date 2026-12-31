package com.tonic.live.debug;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** One activation on the stack of a suspended thread. */
@Getter
@RequiredArgsConstructor
public final class JvmFrame
{
    private final JvmPlace place;
    private final boolean ofStaticMethod;
    /** The bytecode of the method, or an empty array for a native method. */
    private final byte[] code;

    JvmFrame at(int offset)
    {
        return new JvmFrame(new JvmPlace(place.getClassName(), place.getMethodName(), place.getDescriptor(), offset), ofStaticMethod, code);
    }
}
