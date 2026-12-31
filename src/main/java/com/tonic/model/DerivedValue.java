package com.tonic.model;

import java.lang.ref.SoftReference;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** Something worked out from the project's bytecode. It is kept until the bytecode changes or memory runs short, and then worked out again when it is next asked for. */
final class DerivedValue<T>
{

    private final LongSupplier version;
    private final Supplier<T> source;
    private volatile Held<T> held;

    DerivedValue(LongSupplier version, Supplier<T> source)
    {
        this.version = version;
        this.source = source;
    }

    synchronized T get()
    {
        T value = current();
        if (value == null)
        {
            long before = version.getAsLong();
            value = source.get();
            held = new Held<>(before, value);
        }
        return value;
    }

    boolean isReady()
    {
        return current() != null;
    }

    private T current()
    {
        Held<T> last = held;
        return last == null || last.version != version.getAsLong() ? null : last.value.get();
    }

    private static final class Held<T>
    {
        private final long version;
        private final SoftReference<T> value;

        private Held(long version, T value)
        {
            this.version = version;
            this.value = new SoftReference<>(value);
        }
    }
}
