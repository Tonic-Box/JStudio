package com.tonic.util;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Runs the same work on many items at once, leaving one processor to the user interface. */
public final class Parallel
{

    private static final int THREADS = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);

    private Parallel()
    {
    }

    /**
     * Does the work for every item and waits for it. The first failure ends it, once the items being worked on are done.
     *
     * @param <T> the type of the items
     * @param items the items
     * @param cancelled tells whether to leave out the items that are not begun yet
     * @param work the work, called from several threads
     * @throws CancellationException if it was cancelled or the thread was interrupted
     */
    public static <T> void forEach(Collection<T> items, BooleanSupplier cancelled, Consumer<T> work)
    {
        ExecutorService threads = Executors.newFixedThreadPool(Math.max(1, Math.min(THREADS, items.size())), task ->
        {
            Thread thread = new Thread(task, "parallel");
            thread.setDaemon(true);
            return thread;
        });
        try
        {
            List<Future<?>> running = new ArrayList<>();
            for (T item : items)
            {
                running.add(threads.submit(() ->
                {
                    requireWanted(cancelled);
                    work.accept(item);
                }));
            }
            for (Future<?> one : running)
            {
                await(one);
            }
        }
        finally
        {
            threads.shutdownNow();
        }
    }

    private static void requireWanted(BooleanSupplier cancelled)
    {
        if (cancelled.getAsBoolean())
        {
            throw new CancellationException();
        }
    }

    private static void await(Future<?> work)
    {
        try
        {
            work.get();
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new CancellationException();
        }
        catch (ExecutionException e)
        {
            if (e.getCause() instanceof Error)
            {
                throw (Error) e.getCause();
            }
            throw (RuntimeException) e.getCause();
        }
    }
}
