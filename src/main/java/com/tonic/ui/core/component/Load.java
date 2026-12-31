package com.tonic.ui.core.component;

import java.util.concurrent.CancellationException;
import lombok.Getter;

/** One attempt to get what a view shows. */
public final class Load
{

    /**
     * -- GETTER --
     *  Tells whether the user asked for another attempt after one that failed or was cancelled.
     *
     * @return true if it is one
     */
    @Getter
    private final boolean retry;
    /**
     * -- GETTER --
     *  Tells whether the result is no longer wanted, in which case the work should stop.
     *
     * @return true once it was cancelled
     */
    @Getter
    private volatile boolean cancelled;
    private volatile String message;

    Load(boolean retry)
    {
        this.retry = retry;
    }

    /**
     * Tells the user how far the work is.
     *
     * @param progress what is shown while it goes on
     * @throws CancellationException if the result is no longer wanted
     */
    public void report(String progress)
    {
        if (cancelled)
        {
            throw new CancellationException(progress);
        }
        message = progress;
    }

    String getMessage()
    {
        return message;
    }

    void cancel()
    {
        cancelled = true;
    }

    /** The work that gets what a view shows. */
    @FunctionalInterface
    public interface Work<T>
    {
        /**
         * Does the work, off the event thread.
         *
         * @param load tells whether the result is still wanted
         * @return the result
         * @throws Exception if the work fails
         */
        T run(Load load) throws Exception;
    }
}
