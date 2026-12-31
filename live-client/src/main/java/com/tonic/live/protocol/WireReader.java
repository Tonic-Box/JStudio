package com.tonic.live.protocol;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Reads the body of a message in the order a WireWriter wrote it; every method throws an IOException when the message ends too early. */
public final class WireReader
{

    private final DataInputStream in;

    WireReader(byte[] body)
    {
        in = new DataInputStream(new ByteArrayInputStream(body));
    }

    /** Reads one element of a list. */
    @FunctionalInterface
    public interface ItemReader<T>
    {
        /**
         * Reads an element.
         *
         * @param from holds it
         * @return the element
         * @throws IOException if the message ends too early
         */
        T read(WireReader from) throws IOException;
    }

    /** @return the next flag */
    public boolean bool() throws IOException
    {
        return in.readBoolean();
    }

    /** @return the next 32-bit number */
    public int i32() throws IOException
    {
        return in.readInt();
    }

    /** @return the next 64-bit number */
    public long i64() throws IOException
    {
        return in.readLong();
    }

    /** @return the next floating point number */
    public double f64() throws IOException
    {
        return in.readDouble();
    }

    /** @return the next bytes */
    public byte[] bytes() throws IOException
    {
        byte[] value = new byte[length()];
        in.readFully(value);
        return value;
    }

    /** @return the next string */
    public String string() throws IOException
    {
        return new String(bytes(), StandardCharsets.UTF_8);
    }

    /**
     * Reads a list.
     *
     * @param <T> the type of the elements
     * @param reader reads one element
     * @return the elements
     * @throws IOException if the message ends too early
     */
    public <T> List<T> list(ItemReader<T> reader) throws IOException
    {
        int count = length();
        List<T> items = new ArrayList<>(count);
        for (int i = 0; i < count; i++)
        {
            items.add(reader.read(this));
        }
        return items;
    }

    private int length() throws IOException
    {
        int length = in.readInt();
        if (length < 0 || length > in.available())
        {
            throw new IOException("The message is malformed: " + length + " items or bytes announced, " + in.available() + " bytes left");
        }
        return length;
    }
}
