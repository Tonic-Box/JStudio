package com.tonic.ui.core.component;

import com.tonic.event.Event;
import com.tonic.event.EventBus;

import java.awt.Component;
import java.awt.event.HierarchyEvent;

/** Tells when a component comes on screen, as when its tab is selected. */
public final class Showing
{

    private Showing()
    {
    }

    /**
     * Does something each time a component comes on screen.
     *
     * @param component the component
     * @param action is run on the event thread
     */
    public static void onShown(Component component, Runnable action)
    {
        component.addHierarchyListener(e ->
        {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && component.isShowing())
            {
                action.run();
            }
        });
    }

    /**
     * Listens for an event as long as a component is on screen.
     *
     * @param <T> the type of the event
     * @param component the component
     * @param eventType the event's class
     * @param handler receives the events
     */
    public static <T extends Event> void listenWhileShown(Component component, Class<T> eventType, EventBus.EventHandler<T> handler)
    {
        component.addHierarchyListener(e ->
        {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0)
            {
                EventBus.getInstance().unregister(eventType, handler);
                if (component.isShowing())
                {
                    EventBus.getInstance().register(eventType, handler);
                }
            }
        });
    }
}
