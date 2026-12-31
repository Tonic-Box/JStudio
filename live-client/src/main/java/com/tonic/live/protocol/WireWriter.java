package com.tonic.live.protocol;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Collection;

/** Builds the body of a message; numbers are big-endian, strings are UTF-8 and carry a 32-bit length. Every method throws an UncheckedIOException when the message gets too large to send. */
public final class WireWriter
{

    /** The largest message that is sent or accepted. */
    static final int LARGEST = 256 << 20;

    private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    private final DataOutputStream out = new DataOutputStream(bytes);

    /** Writes one element of a list. */
    @FunctionalInterface
    public interface ItemWriter<T>
    {
        /**
         * Writes an element.
         *
         * @param item the element
         * @param to receives it
         */
        void write(T item, WireWriter to);
    }

    private interface Step
    {
        void run() throws IOException;
    }

    private WireWriter write(Step step)
    {
        try
        {
            step.run();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
        if (bytes.size() > LARGEST)
        {
            throw new UncheckedIOException(new IOException("This is too large to send: more than " + (LARGEST >> 20) + " MB"));
        }
        return this;
    }

    /**
     * Appends a flag.
     *
     * @param value the flag
     * @return this writer
     */
    public WireWriter bool(boolean value)
    {
        return write(() -> out.writeBoolean(value));
    }

    /**
     * Appends a 32-bit number.
     *
     * @param value the number
     * @return this writer
     */
    public WireWriter i32(int value)
    {
        return write(() -> out.writeInt(value));
    }

    /**
     * Appends a 64-bit number.
     *
     * @param value the number
     * @return this writer
     */
    public WireWriter i64(long value)
    {
        return write(() -> out.writeLong(value));
    }

    /**
     * Appends a floating point number.
     *
     * @param value the number
     * @return this writer
     */
    public WireWriter f64(double value)
    {
        return write(() -> out.writeDouble(value));
    }

    /**
     * Appends bytes with their length.
     *
     * @param value the bytes
     * @return this writer
     */
    public WireWriter bytes(byte[] value)
    {
        return write(() ->
        {
            out.writeInt(value.length);
            out.write(value);
        });
    }

    /**
     * Appends a string.
     *
     * @param value the string
     * @return this writer
     */
    public WireWriter string(String value)
    {
        return bytes(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Appends a list with its length.
     *
     * @param <T> the type of the elements
     * @param items the elements
     * @param writer writes one element
     * @return this writer
     */
    public <T> WireWriter list(Collection<T> items, ItemWriter<T> writer)
    {
        i32(items.size());
        items.forEach(item -> writer.write(item, this));
        return this;
    }

    /** @return how many bytes were written */
    public int size()
    {
        return bytes.size();
    }

    byte[] toBytes()
    {
        return bytes.toByteArray();
    }
}
