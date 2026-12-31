package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A bridge whose functions take handlers, which are called for the parts of the code they are meant for. */
public abstract class AbstractHandlerBridge extends AbstractBridge
{

    private static final Object REMOVAL = new Object();

    private final Map<String, List<ScriptFunction>> handlers = new LinkedHashMap<>();
    private final List<ScriptFunction> endings = new ArrayList<>();
    private final ScriptValue target;

    /**
     * Creates the bridge.
     *
     * @param name the name scripts reach it by
     * @param target the class and method being worked on, handed to every handler
     */
    protected AbstractHandlerBridge(String name, ScriptValue target)
    {
        super(name);
        this.target = target;
    }

    /**
     * Adds functions that take handlers, the one that takes what is called when all of them are done, and those that give what a handler returns to remove or keep something.
     *
     * @param object the object to add them to
     * @param events the functions' names
     */
    protected final void addEvents(ScriptObject object, String... events)
    {
        object.function("remove", () -> REMOVAL);
        object.function("keep", () -> null);
        object.function("onEnd", ending ->
        {
            endings.add(ending.asFunction());
            return null;
        });
        for (String event : events)
        {
            object.function(event, handler ->
            {
                handlers.computeIfAbsent(event, k -> new ArrayList<>()).add(handler.asFunction());
                return null;
            });
        }
    }

    /**
     * Returns the handlers of an event.
     *
     * @param event the name of the function that took them
     * @return the handlers in the order they were added
     */
    protected final List<ScriptFunction> handlersOf(String event)
    {
        return handlers.getOrDefault(event, List.of());
    }

    /**
     * Calls a handler.
     *
     * @param handler the handler
     * @param subject what it is called for
     * @return what it returns
     */
    protected final ScriptValue call(ScriptFunction handler, ScriptValue subject)
    {
        return handler.callWith(subject, target);
    }

    /**
     * Tells whether a handler asks to remove what it was called for.
     *
     * @param result what the handler returned
     * @return whether it does
     */
    protected static boolean isRemoval(ScriptValue result)
    {
        return result.asJava(Object.class) == REMOVAL;
    }

    /** Calls what the script wants to do when all handlers are done. */
    final void end()
    {
        endings.forEach(ScriptFunction::callWith);
    }

    /** @return whether the script gave any handler */
    public final boolean hasHandlers()
    {
        return !handlers.isEmpty();
    }
}
