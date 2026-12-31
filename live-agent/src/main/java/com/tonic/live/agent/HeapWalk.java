package com.tonic.live.agent;

import com.tonic.live.protocol.WalkEnd;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Visits what can be reached from the static fields of the program's classes, its threads and its windows, nearest first. */
final class HeapWalk
{

    private static final long LONGEST = TimeUnit.SECONDS.toNanos(6);

    /** Receives what the walk comes across. */
    interface Visitor
    {
        /** An object other than a string or a boxed primitive. */
        void object(Object object);

        /** Tells whether primitive fields and elements of a type are to be read. */
        boolean wants(Class<?> primitive);

        /** A string, a boxed or a wanted primitive in a field of an object, a static field where there is no owner, or an array element where there is no field. */
        void value(Object owner, Field field, int index, Object value);

        /** Tells whether nothing more is needed. */
        boolean isFull();
    }

    private final Visitor visitor;
    private final int maxObjects;
    private final Queue<Object> queue = new ArrayDeque<>();
    private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<Class<?>, List<Field>> fields = new HashMap<>();

    HeapWalk(Visitor visitor, int maxObjects)
    {
        this.visitor = visitor;
        this.maxObjects = maxObjects;
    }

    void addRoots(Stream<Class<?>> classes)
    {
        List<Class<?>> initialized = classes.filter(Reflection::isInitialized).collect(Collectors.toList());
        for (Class<?> type : initialized)
        {
            if (type.getName().equals("java.awt.Window"))
            {
                add(windows(type));
            }
            if (!Reflection.isPlatform(type))
            {
                Reflection.staticFields(type).forEach(field -> read(null, field));
            }
        }
        Thread.getAllStackTraces().keySet().forEach(this::add);
    }

    private static Object windows(Class<?> window)
    {
        try
        {
            return window.getMethod("getWindows").invoke(null);
        }
        catch (ReflectiveOperationException e)
        {
            return null;
        }
    }

    void add(Object object)
    {
        if (object != null && !Values.isValue(object) && !LoadedClasses.isAgentClass(object.getClass()) && seen.add(object))
        {
            queue.add(object);
        }
    }

    WalkEnd run()
    {
        long deadline = System.nanoTime() + LONGEST;
        int visited = 0;
        while (!queue.isEmpty() && !visitor.isFull())
        {
            if (visited++ >= maxObjects)
            {
                return WalkEnd.OBJECT_LIMIT;
            }
            if (System.nanoTime() - deadline > 0)
            {
                return WalkEnd.TIME_LIMIT;
            }
            visit(queue.remove());
        }
        return visitor.isFull() ? WalkEnd.RESULT_LIMIT : WalkEnd.COMPLETE;
    }

    private void visit(Object object)
    {
        visitor.object(object);
        Class<?> type = object.getClass();
        if (!type.isArray())
        {
            fields.computeIfAbsent(type, Reflection::instanceFields).forEach(field -> read(object, field));
            return;
        }
        if (type.getComponentType().isPrimitive() && !visitor.wants(type.getComponentType()))
        {
            return;
        }
        for (int i = 0; i < Array.getLength(object); i++)
        {
            pass(object, null, i, Array.get(object, i));
        }
    }

    private void read(Object owner, Field field)
    {
        if (field.getType().isPrimitive() && !visitor.wants(field.getType()))
        {
            return;
        }
        pass(owner, field, -1, valueOf(owner, field));
    }

    private static Object valueOf(Object owner, Field field)
    {
        try
        {
            return field.get(owner);
        }
        catch (IllegalAccessException | LinkageError e)
        {
            return null;
        }
    }

    private void pass(Object owner, Field field, int index, Object value)
    {
        if (value != null && Values.isValue(value))
        {
            visitor.value(owner, field, index, value);
        }
        else
        {
            add(value);
        }
    }
}
