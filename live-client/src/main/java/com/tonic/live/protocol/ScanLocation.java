package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** One value-scan result: a stable agent-side id, the owning field's identity, a readable path, and the current value. */
public final class ScanLocation
{

    @Getter
    private final long id;
    @Getter
    private final String declaringClass;
    @Getter
    private final String fieldName;
    @Getter
    private final String fieldDesc;
    @Getter
    private final String object;
    @Getter
    private final String value;
    private final int flags;

    /**
     * Creates a scan result.
     *
     * @param id the agent's stable id for the location
     * @param declaringClass the internal name of the field's declaring class, or empty when there is none
     * @param fieldName the field name, or the index of an array element such as [3]
     * @param fieldDesc the descriptor of the field's or element's type
     * @param object the object that has the field or element, such as a.B@1f, or empty for a static field and an object that is gone
     * @param value the current value as text
     * @param flags the pinned, frozen and collected bits
     */
    public ScanLocation(long id, String declaringClass, String fieldName, String fieldDesc, String object, String value, int flags)
    {
        this.id = id;
        this.declaringClass = declaringClass;
        this.fieldName = fieldName;
        this.fieldDesc = fieldDesc;
        this.object = object;
        this.value = value;
        this.flags = flags;
    }

    /**
     * Reports whether the location's value is held by a freeze.
     *
     * @return true when frozen
     */
    public boolean isFrozen()
    {
        return (flags & LiveProtocol.FLAG_FROZEN) != 0;
    }

    /**
     * Reports whether the result names a declared field that the static tools, such as usages and rename, can act on.
     *
     * @return true for a field, false for an element of an array
     */
    public boolean hasField()
    {
        return !declaringClass.isEmpty();
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i64(id).string(declaringClass).string(fieldName).string(fieldDesc).string(object).string(value).i32(flags);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static ScanLocation read(WireReader from) throws IOException
    {
        return new ScanLocation(from.i64(), from.string(), from.string(), from.string(), from.string(), from.string(), from.i32());
    }
}
