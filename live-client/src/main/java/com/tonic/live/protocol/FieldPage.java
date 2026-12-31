package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Getter;

/** The fields of a live object, or some of the elements of a live array. */
@Getter
public final class FieldPage
{
    /** The descriptor of the object's own class. */
    private final String typeDesc;
    private final List<LiveField> fields;
    /** How many fields or elements there are in all. */
    private final int total;

    /**
     * Creates a page.
     *
     * @param typeDesc the descriptor of the object's own class
     * @param fields the fields or elements
     * @param total how many there are in all
     */
    public FieldPage(String typeDesc, List<LiveField> fields, int total)
    {
        this.typeDesc = typeDesc;
        this.fields = fields;
        this.total = total;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(typeDesc).list(fields, LiveField::write).i32(total);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static FieldPage read(WireReader from) throws IOException
    {
        return new FieldPage(from.string(), from.list(LiveField::read), from.i32());
    }
}
