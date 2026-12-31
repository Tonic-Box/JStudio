package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** A static method of a class in the target JVM: its name and JVM descriptor. */
@Getter
public final class StaticMethod
{
    private final String name;
    private final String desc;

    /**
     * Creates a method entry.
     *
     * @param name the method name
     * @param desc the method's JVM descriptor
     */
    public StaticMethod(String name, String desc)
    {
        this.name = name;
        this.desc = desc;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(name).string(desc);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static StaticMethod read(WireReader from) throws IOException
    {
        return new StaticMethod(from.string(), from.string());
    }
}
