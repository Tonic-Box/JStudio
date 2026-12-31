package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** One field of a live object or one element of a live array, with its current value and, for a reference, a handle to the object. */
@Getter
public final class LiveField
{
    /** The binary name of the class that declares the field, or empty for an array element. */
    private final String declaringClass;
    /** The field's name, or the element's index in brackets. */
    private final String name;
    private final String typeDesc;
    /** The value as text; what can be edited can be read back from it. */
    private final String display;
    private final long refHandleId;
    private final boolean editable;

    /**
     * Creates a field entry.
     *
     * @param declaringClass the binary name of the declaring class, or empty for an array element
     * @param name the field's name, or the element's index in brackets
     * @param typeDesc the JVM type descriptor
     * @param display the current value as text
     * @param refHandleId the handle of the referenced object, or 0 for a primitive, a string or null
     * @param editable whether a new value can be typed
     */
    public LiveField(String declaringClass, String name, String typeDesc, String display, long refHandleId, boolean editable)
    {
        this.declaringClass = declaringClass;
        this.name = name;
        this.typeDesc = typeDesc;
        this.display = display;
        this.refHandleId = refHandleId;
        this.editable = editable;
    }

    /**
     * Reports whether the value is an object that can be looked into.
     *
     * @return true when there is a reference handle
     */
    public boolean isReference()
    {
        return refHandleId != 0;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(declaringClass).string(name).string(typeDesc).string(display).i64(refHandleId).bool(editable);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static LiveField read(WireReader from) throws IOException
    {
        return new LiveField(from.string(), from.string(), from.string(), from.string(), from.i64(), from.bool());
    }
}
