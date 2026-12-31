package com.tonic.ui.core;

import javax.swing.SwingUtilities;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Helper for running work off the EDT and then handing its result or failure back to the EDT. Work never waits for other work to finish. */
public final class SwingWorkers
{

    private static final AtomicInteger THREADS = new AtomicInteger();
    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(work ->
    {
        Thread thread = new Thread(work, "background-" + THREADS.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    });

    private SwingWorkers()
    {
    }

    /**
     * Runs work on a background thread, then calls exactly one of the two callbacks on the EDT.
     *
     * @param <T> the result type
     * @param work the work to run
     * @param onSuccess receives the work's result
     * @param onError receives what the work threw
     */
    public static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Throwable> onError)
    {
        WORKERS.execute(() ->
        {
            T value;
            try
            {
                value = work.call();
            }
            catch (Throwable failure)
            {
                SwingUtilities.invokeLater(() -> onError.accept(failure));
                return;
            }
            SwingUtilities.invokeLater(() -> onSuccess.accept(value));
        });
    }
}
