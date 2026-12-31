package com.tonic.event.events;

import com.tonic.event.Event;

/** Posted when the debugger shows another activation of the call stack or none, so that the source shows the values of its variables. */
public class DebugFrameShownEvent extends Event
{
    /**
     * Creates the event.
     *
     * @param source the poster
     */
    public DebugFrameShownEvent(Object source)
    {
        super(source);
    }
}
