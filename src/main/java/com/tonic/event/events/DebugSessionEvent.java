package com.tonic.event.events;

import com.tonic.event.Event;
import com.tonic.service.debug.DebugSession;
import lombok.Getter;

/** Posted when a debugging session starts, moves, stops or ends; the session itself knows which of these it was. */
@Getter
public class DebugSessionEvent extends Event
{
    private final DebugSession session;

    /**
     * Creates the event.
     *
     * @param source the poster
     * @param session the session that changed
     */
    public DebugSessionEvent(Object source, DebugSession session)
    {
        super(source);
        this.session = session;
    }
}
