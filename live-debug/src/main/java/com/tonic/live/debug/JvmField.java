package com.tonic.live.debug;

import com.sun.jdi.Field;
import lombok.Getter;

/** An instance field of an object in a suspended JVM, with its value. */
@Getter
public final class JvmField
{
    private final Field field;
    private final JvmValue value;

    JvmField(Field field, JvmValue value)
    {
        this.field = field;
        this.value = value;
    }

    /**
     * Names the field.
     *
     * @return its name in the JVM
     */
    public String getName()
    {
        return field.name();
    }

    /**
     * Names the class that declares the field.
     *
     * @return its binary name, with dots
     */
    public String getOwner()
    {
        return field.declaringType().name();
    }

    /**
     * Gives the declared type.
     *
     * @return the type descriptor
     */
    public String getDescriptor()
    {
        return field.signature();
    }
}
