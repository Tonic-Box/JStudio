package com.tonic.live.debug;

import com.sun.jdi.ArrayReference;
import com.sun.jdi.BooleanValue;
import com.sun.jdi.ByteValue;
import com.sun.jdi.CharValue;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.PrimitiveValue;
import com.sun.jdi.ShortValue;
import com.sun.jdi.StringReference;
import com.sun.jdi.Value;
import com.sun.jdi.FloatValue;
import com.sun.jdi.IntegerValue;
import com.sun.jdi.LongValue;
import lombok.AccessLevel;
import lombok.Getter;

import java.util.stream.Collectors;

/** A value read from a suspended JVM. */
@Getter
public final class JvmValue
{
    @Getter(AccessLevel.PACKAGE)
    private final Value value;
    /** The descriptor of the type the value has, or null for a null reference. */
    private final String descriptor;
    /** The number of elements of an array, or -1 for any other value. */
    private final int length;

    JvmValue(Value value)
    {
        this.value = value;
        this.descriptor = value == null ? null : value.type().signature();
        this.length = value instanceof ArrayReference ? ((ArrayReference) value).length() : -1;
    }

    /**
     * Tells objects with fields or elements from plain values.
     *
     * @return true for an object that is not a string
     */
    public boolean isObject()
    {
        return value instanceof ObjectReference && !(value instanceof StringReference);
    }

    /**
     * Tells one object from another.
     *
     * @return the number the JVM knows the object by
     */
    public long getId()
    {
        return ((ObjectReference) value).uniqueID();
    }

    /**
     * Copies a value that is no object.
     *
     * @return a boxed primitive, a string, or null for a null reference
     */
    public Object getPlain()
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof StringReference)
        {
            return ((StringReference) value).value();
        }
        if (value instanceof BooleanValue)
        {
            return ((BooleanValue) value).value();
        }
        if (value instanceof CharValue)
        {
            return ((CharValue) value).value();
        }
        PrimitiveValue number = (PrimitiveValue) value;
        if (value instanceof ByteValue)
        {
            return number.byteValue();
        }
        if (value instanceof ShortValue)
        {
            return number.shortValue();
        }
        if (value instanceof IntegerValue)
        {
            return number.intValue();
        }
        if (value instanceof LongValue)
        {
            return number.longValue();
        }
        return value instanceof FloatValue ? (Object) number.floatValue() : (Object) number.doubleValue();
    }

    /**
     * Reads the start of an array of characters.
     *
     * @param most the most characters to read
     * @return the characters as text
     */
    public String getCharacters(int most)
    {
        int count = Math.min(length, most);
        return count == 0 ? "" : ((ArrayReference) value).getValues(0, count).stream().map(character -> String.valueOf(((CharValue) character).value())).collect(Collectors.joining());
    }
}
