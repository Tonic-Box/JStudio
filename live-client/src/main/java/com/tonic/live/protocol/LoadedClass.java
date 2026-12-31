package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** A class loaded in the target JVM: its internal name, its access flags and how many class loaders have one of this name. */
@Getter
public final class LoadedClass
{
    private final String internalName;
    private final int accessFlags;
    /** Whether the class comes with Java itself. */
    private final boolean platform;
    /** More than one when several loaders define the name; every request is then about the one the agent chose first. */
    private final int loaderCount;

    /**
     * Creates a class entry.
     *
     * @param internalName the class's internal name, with slashes
     * @param accessFlags the JVM access flags
     * @param platform whether the class comes with Java itself
     * @param loaderCount how many class loaders have a class of this name
     */
    public LoadedClass(String internalName, int accessFlags, boolean platform, int loaderCount)
    {
        this.internalName = internalName;
        this.accessFlags = accessFlags;
        this.platform = platform;
        this.loaderCount = loaderCount;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(internalName).i32(accessFlags).bool(platform).i32(loaderCount);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static LoadedClass read(WireReader from) throws IOException
    {
        return new LoadedClass(from.string(), from.i32(), from.bool(), from.i32());
    }
}
