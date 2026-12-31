package com.tonic.event.events;

import com.tonic.event.Event;

/** Posted when classes of the attached JVM were given other code, after which the JVM has forgotten the breakpoints in them. */
public class LiveCodeReplacedEvent extends Event
{

    /**
     * Creates the event.
     *
     * @param source the poster
     */
    public LiveCodeReplacedEvent(Object source)
    {
        super(source);
    }
}
