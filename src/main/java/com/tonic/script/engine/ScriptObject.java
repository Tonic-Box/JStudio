package com.tonic.script.engine;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.Getter;

/** The named members of a script object. An object that stands for a Java one is not changed by scripts, and its members can be worked out when they are first read. */
public final class ScriptObject
{

    private final Map<String, ScriptValue> members = new LinkedHashMap<>();
    private final Map<String, Supplier<?>> unread = new HashMap<>();
    @Getter
    private final Object origin;

    /** Creates an empty object that scripts can add members to. */
    public ScriptObject()
    {
        this(null);
    }

    /**
     * Creates an empty object that stands for a Java one.
     *
     * @param origin the Java object, or null
     */
    public ScriptObject(Object origin)
    {
        this.origin = origin;
    }

    /**
     * Adds a member.
     *
     * @param name its name
     * @param value its value, script or Java
     * @return this
     */
    public ScriptObject value(String name, Object value)
    {
        members.put(name, ScriptValue.of(value));
        unread.remove(name);
        return this;
    }

    /**
     * Adds a member that is worked out when it is first read.
     *
     * @param name its name
     * @param value gives its value, script or Java
     * @return this
     */
    public ScriptObject lazy(String name, Supplier<?> value)
    {
        members.put(name, ScriptValue.NULL);
        unread.put(name, value);
        return this;
    }

    /**
     * Adds a function without parameters.
     *
     * @param name its name
     * @param work gives the result, script or Java
     * @return this
     */
    public ScriptObject function(String name, Supplier<?> work)
    {
        return value(name, ScriptFunction.of(work));
    }

    /**
     * Adds a function with one parameter.
     *
     * @param name its name
     * @param work gives the result, script or Java
     * @return this
     */
    public ScriptObject function(String name, Function<ScriptValue, ?> work)
    {
        return value(name, ScriptFunction.of(work));
    }

    /**
     * Adds a function with two parameters.
     *
     * @param name its name
     * @param work gives the result, script or Java
     * @return this
     */
    public ScriptObject function(String name, BiFunction<ScriptValue, ScriptValue, ?> work)
    {
        return value(name, ScriptFunction.of(work));
    }

    /**
     * Adds a function with any number of parameters.
     *
     * @param name its name
     * @param work gives the result, script or Java
     * @return this
     */
    public ScriptObject variadic(String name, Function<List<ScriptValue>, ?> work)
    {
        return value(name, ScriptFunction.ofAll(work));
    }

    /**
     * Reads a member.
     *
     * @param name its name
     * @return its value, or the null value when there is no such member
     */
    public ScriptValue get(String name)
    {
        Supplier<?> pending = unread.remove(name);
        if (pending != null)
        {
            members.put(name, ScriptValue.of(pending.get()));
        }
        return members.getOrDefault(name, ScriptValue.NULL);
    }

    /**
     * Sets a member for a script.
     *
     * @param name its name
     * @param value its value
     * @throws ScriptException if the object stands for a Java one
     */
    public void set(String name, ScriptValue value)
    {
        if (origin != null)
        {
            throw new ScriptException("'" + name + "' cannot be set, because this object is not the script's own");
        }
        value(name, value);
    }

    /**
     * Tells whether there is a member.
     *
     * @param name its name
     * @return whether there is one
     */
    public boolean has(String name)
    {
        return members.containsKey(name);
    }

    /**
     * Returns the names of the members in the order they were added.
     *
     * @return an unmodifiable view
     */
    public Set<String> names()
    {
        return Collections.unmodifiableSet(members.keySet());
    }
}
