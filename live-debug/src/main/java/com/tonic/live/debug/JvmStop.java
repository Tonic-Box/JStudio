package com.tonic.live.debug;

import com.sun.jdi.ThreadReference;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.request.EventRequest;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Why and where a JVM under a debugger has stopped. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class JvmStop
{
    /** What made the JVM stop. */
    public enum Reason
    {
        BREAKPOINT,
        STEP,
        PAUSE,
        /** The JVM ended or the connection to it was closed. */
        ENDED
    }

    private final Reason reason;
    /** The instruction the thread runs next, or null when no thread could be shown. */
    private final JvmPlace place;
    /** The number of activations on the stack of the thread. */
    private final int depth;
    @Getter(AccessLevel.PACKAGE)
    private final ThreadReference thread;
    @Getter(AccessLevel.PACKAGE)
    private final EventRequest request;
    @Getter(AccessLevel.PACKAGE)
    private final EventSet events;

    static JvmStop ended()
    {
        return new JvmStop(Reason.ENDED, null, 0, null, null, null);
    }
}
