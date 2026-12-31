package com.tonic.live.agent;

import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.ScanLocation;
import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParseException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;

/** A field or array element a scan found. It does not keep the object it belongs to from being collected. */
final class Place
{

    private final long id;
    /** The object that has the field or the array, or null for a static field. */
    private final WeakReference<Object> owner;
    /** The field, or null for an array element. */
    private final Field field;
    private final int index;
    private final Class<?> type;
    private Object last;

    Place(long id, Object owner, Field field, int index, Object value)
    {
        this.id = id;
        this.owner = owner == null ? null : new WeakReference<>(owner);
        this.field = field;
        this.index = index;
        this.type = field == null ? owner.getClass().getComponentType() : field.getType();
        this.last = value;
    }

    long getId()
    {
        return id;
    }

    /** The value the last scan saw. */
    Object getLast()
    {
        return last;
    }

    void setLast(Object value)
    {
        last = value;
    }

    /** Reads the current value; null when the object is gone. */
    Object read()
    {
        Object object = owner == null ? null : owner.get();
        if (owner != null && object == null)
        {
            return null;
        }
        try
        {
            return field == null ? Array.get(object, index) : field.get(object);
        }
        catch (IllegalAccessException e)
        {
            return null;
        }
    }

    Object parse(String text) throws ValueParseException
    {
        return Values.parse(text, type.isPrimitive() ? type : last.getClass());
    }

    void write(Object value) throws RequestException
    {
        if (field != null && Reflection.isFinal(field))
        {
            throw new RequestException(field.getName() + " is final");
        }
        if (!hold(value))
        {
            throw new RequestException("The program no longer uses this object");
        }
    }

    /** Writes a value and tells whether the place still exists. */
    boolean hold(Object value)
    {
        Object object = owner == null ? null : owner.get();
        if (owner != null && object == null)
        {
            return false;
        }
        if (field == null)
        {
            Array.set(object, index, value);
            return true;
        }
        try
        {
            field.set(object, value);
            return true;
        }
        catch (IllegalAccessException e)
        {
            return false;
        }
    }

    ScanLocation describe(boolean pinned, boolean frozen)
    {
        Object value = read();
        boolean collected = owner != null && owner.get() == null;
        int flags = (pinned ? LiveProtocol.FLAG_PINNED : 0) | (frozen ? LiveProtocol.FLAG_FROZEN : 0) | (collected ? LiveProtocol.FLAG_COLLECTED : 0);
        String declaringClass = field == null ? "" : field.getDeclaringClass().getName().replace('.', '/');
        String name = field == null ? "[" + index + "]" : field.getName();
        String object = owner == null || collected ? "" : Values.label(owner.get());
        return new ScanLocation(id, declaringClass, name, TypeNames.descriptorOf(type), object, collected ? "(collected)" : Values.describe(value), flags);
    }
}
