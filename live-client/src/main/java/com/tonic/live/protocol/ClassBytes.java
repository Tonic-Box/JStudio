package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** The bytecode of one loaded class, or why the target does not give it. */
@Getter
public final class ClassBytes
{
    private final String internalName;
    /** The class file, or null when there is an error. */
    private final byte[] bytes;
    /** Why there is no class file, or null when there is one. */
    private final String error;

    private ClassBytes(String internalName, byte[] bytes, String error)
    {
        this.internalName = internalName;
        this.bytes = bytes;
        this.error = error;
    }

    /**
     * Creates the entry of a class that was read.
     *
     * @param internalName the class's internal name
     * @param bytes the class file
     * @return the entry
     */
    public static ClassBytes of(String internalName, byte[] bytes)
    {
        return new ClassBytes(internalName, bytes, null);
    }

    /**
     * Creates the entry of a class that could not be read.
     *
     * @param internalName the class's internal name
     * @param error the reason
     * @return the entry
     */
    public static ClassBytes failed(String internalName, String error)
    {
        return new ClassBytes(internalName, null, error);
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.string(internalName).bool(error == null);
        if (error == null)
        {
            to.bytes(bytes);
        }
        else
        {
            to.string(error);
        }
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static ClassBytes read(WireReader from) throws IOException
    {
        String internalName = from.string();
        return from.bool() ? of(internalName, from.bytes()) : failed(internalName, from.string());
    }
}
