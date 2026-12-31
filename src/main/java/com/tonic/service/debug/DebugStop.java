package com.tonic.service.debug;

import com.tonic.model.CodePlace;
import lombok.Getter;

/** Why and where a debugged program stopped. */
@Getter
public final class DebugStop
{
    /** What made the program stop. */
    public enum Reason
    {
        BREAKPOINT,
        STEP,
        PAUSE,
        /** The program or the connection to it has ended. */
        ENDED
    }

    private final Reason reason;
    /** The instruction that runs next, or null when none can be shown. */
    private final CodePlace place;
    /** The number of activations on the call stack. */
    private final int depth;
    /** How the program ended, or null while it can go on. */
    private final String ending;

    /**
     * Describes a stop from which the program can go on.
     *
     * @param reason what made it stop
     * @param place the instruction that runs next, or null
     * @param depth the number of activations on the call stack
     */
    public DebugStop(Reason reason, CodePlace place, int depth)
    {
        this(reason, place, depth, null);
    }

    private DebugStop(Reason reason, CodePlace place, int depth, String ending)
    {
        this.reason = reason;
        this.place = place;
        this.depth = depth;
        this.ending = ending;
    }

    /**
     * Describes the end of the program.
     *
     * @param ending how it ended
     * @return the stop
     */
    public static DebugStop ended(String ending)
    {
        return new DebugStop(Reason.ENDED, null, 0, ending);
    }

    /**
     * Tells whether the program is over.
     *
     * @return true if it cannot go on
     */
    public boolean isEnd()
    {
        return reason == Reason.ENDED;
    }
}
