package com.tonic.service;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.yabr.parser.ClassFile;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Writes the source of classes. The source of a class is written once for all who ask, stops when it is no longer wanted, and is given up on after a time limit. All of it blocks and does not belong on the event thread. */
public final class ClassSources
{

    private static final int TIME_LIMIT_SECONDS = 120;
    private static final long STACK_BYTES = 32L << 20;
    private static final long POLL_MILLIS = 50;

    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final ExecutorService WRITERS = Executors.newCachedThreadPool(work ->
    {
        Thread thread = new Thread(null, work, "decompiler-" + THREADS.incrementAndGet(), STACK_BYTES);
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        return thread;
    });
    private static final Set<ClassEntryModel> BEING_WRITTEN = Collections.newSetFromMap(new IdentityHashMap<>());

    private ClassSources()
    {
    }

    /**
     * Returns the source of a project's class, writing it unless it was written before.
     *
     * @param entry the class
     * @return the source of the class as it is
     * @throws IllegalStateException if it cannot be written, or not within the time limit
     */
    public static ClassSource of(ClassEntryModel entry)
    {
        return of(entry, () -> false);
    }

    /**
     * Returns the source of a project's class, writing it unless it was written before.
     *
     * @param entry the class
     * @param cancelled tells whether it is still wanted
     * @return the source of the class as it is
     * @throws CancellationException if it is no longer wanted or the thread was interrupted
     * @throws IllegalStateException if it cannot be written, or not within the time limit
     */
    public static ClassSource of(ClassEntryModel entry, BooleanSupplier cancelled)
    {
        return of(entry, cancelled, TIME_LIMIT_SECONDS);
    }

    /**
     * Returns the source of a project's class as {@code of} does, but with all the time it takes.
     *
     * @param entry the class
     * @param cancelled tells whether it is still wanted
     * @return the source of the class as it is
     * @throws CancellationException if it is no longer wanted or the thread was interrupted
     * @throws IllegalStateException if it cannot be written
     */
    public static ClassSource ofSlow(ClassEntryModel entry, BooleanSupplier cancelled)
    {
        return of(entry, cancelled, Integer.MAX_VALUE);
    }

    private static ClassSource of(ClassEntryModel entry, BooleanSupplier cancelled, int seconds)
    {
        ClassSource source = entry.getSource();
        if (source != null)
        {
            return source;
        }
        awaitTurn(entry, cancelled);
        try
        {
            source = entry.getSource();
            while (source == null)
            {
                source = written(entry, cancelled, seconds);
            }
            return source;
        }
        finally
        {
            endTurn(entry);
        }
    }

    private static void awaitTurn(ClassEntryModel entry, BooleanSupplier cancelled)
    {
        synchronized (BEING_WRITTEN)
        {
            while (!BEING_WRITTEN.add(entry))
            {
                try
                {
                    BEING_WRITTEN.wait(POLL_MILLIS);
                }
                catch (InterruptedException e)
                {
                    throw new CancellationException(entry.getClassName());
                }
                if (cancelled.getAsBoolean())
                {
                    throw new CancellationException(entry.getClassName());
                }
            }
        }
    }

    private static void endTurn(ClassEntryModel entry)
    {
        synchronized (BEING_WRITTEN)
        {
            BEING_WRITTEN.remove(entry);
            BEING_WRITTEN.notifyAll();
        }
    }

    private static ClassSource written(ClassEntryModel entry, BooleanSupplier cancelled, int seconds)
    {
        int version = entry.getSourceVersion();
        try
        {
            ClassSource source = write(entry.getClassFile(), true, cancelled, seconds);
            return entry.keepSource(source, version) ? source : null;
        }
        catch (IllegalStateException e)
        {
            if (version != entry.getSourceVersion())
            {
                return null;
            }
            throw e;
        }
    }

    /**
     * Writes the source of a class file.
     *
     * @param classFile the class, in the pool that holds the classes declared inside it
     * @param cancelled tells whether it is still wanted
     * @return the source
     * @throws CancellationException if it is no longer wanted or the thread was interrupted
     * @throws IllegalStateException if it cannot be written, or not within the time limit
     */
    public static ClassSource write(ClassFile classFile, BooleanSupplier cancelled)
    {
        return write(classFile, true, cancelled, TIME_LIMIT_SECONDS);
    }

    /**
     * Writes the source of a class file without the classes declared inside it.
     *
     * @param classFile the class
     * @param cancelled tells whether it is still wanted
     * @return the source
     * @throws CancellationException if it is no longer wanted or the thread was interrupted
     * @throws IllegalStateException if it cannot be written, or not within the time limit
     */
    public static ClassSource writeAlone(ClassFile classFile, BooleanSupplier cancelled)
    {
        return write(classFile, false, cancelled, TIME_LIMIT_SECONDS);
    }

    private static ClassSource write(ClassFile classFile, boolean withNested, BooleanSupplier cancelled, int seconds)
    {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        AtomicBoolean interrupted = new AtomicBoolean();
        Future<ClassSource> writing = WRITERS.submit(() -> ClassSource.of(Decompilers.of(classFile, withNested, () -> interrupted.get() || cancelled.getAsBoolean() || System.nanoTime() - deadline > 0).decompileWithLineMap()));
        try
        {
            return writing.get();
        }
        catch (InterruptedException e)
        {
            interrupted.set(true);
            throw new CancellationException(classFile.getClassName());
        }
        catch (ExecutionException e)
        {
            Throwable cause = e.getCause();
            if (cause instanceof CancellationException && cancelled.getAsBoolean())
            {
                throw (CancellationException) cause;
            }
            String reason = cause instanceof CancellationException ? "it took longer than " + seconds + " seconds" : cause.toString();
            throw new IllegalStateException(classFile.getClassName() + " could not be decompiled: " + reason, cause);
        }
    }
}
