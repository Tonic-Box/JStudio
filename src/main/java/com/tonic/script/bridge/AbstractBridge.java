package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import lombok.Getter;

/** Something scripts can use, reached by a name of its own. */
@Getter
public abstract class AbstractBridge
{

    private final String name;

    /**
     * Creates the bridge.
     *
     * @param name the name scripts reach it by
     */
    protected AbstractBridge(String name)
    {
        this.name = name;
    }

    /**
     * Makes the object scripts see.
     *
     * @return the object
     */
    public final ScriptValue createObject()
    {
        ScriptObject object = new ScriptObject(this);
        addMembers(object);
        return ScriptValue.of(object);
    }

    /**
     * Adds what scripts can use.
     *
     * @param object the object to add it to
     */
    protected abstract void addMembers(ScriptObject object);

    @Override
    public String toString()
    {
        return "[" + name + "]";
    }
}
