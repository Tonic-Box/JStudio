package com.tonic.live.agent;

/** Where the debugger puts objects it found, for the agent to take. */
public final class DropBox
{

    /** The objects, or null when there are none. */
    public static volatile Object[] BOX;

    private DropBox()
    {
    }

    static Object[] take()
    {
        Object[] objects = BOX;
        BOX = null;
        return objects == null ? new Object[0] : objects;
    }
}
