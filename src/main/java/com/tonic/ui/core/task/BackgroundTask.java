package com.tonic.ui.core.task;

import com.tonic.event.EventBus;
import com.tonic.event.events.TaskProgressEvent;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.util.Failures;

import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/** Work the user asked for, run off the event thread with its progress in the status bar. */
public final class BackgroundTask<T>
{

    private static final long REPORT_INTERVAL_NANOS = 50_000_000L;

    private final String title;
    private final boolean cancellable;
    private volatile boolean cancelled;
    private long lastReport;

    private BackgroundTask(String title, boolean cancellable)
    {
        this.title = title;
        this.cancellable = cancellable;
    }

    /**
     * Starts work that runs to its end.
     *
     * @param <T> the result type
     * @param title what is shown while it runs
     * @param work the work, given a receiver for its progress
     * @param done receives the result on the event thread
     * @param failed receives what the work threw, on the event thread
     * @return the running task
     */
    public static <T> BackgroundTask<T> start(String title, Work<T> work, Consumer<T> done, Consumer<Throwable> failed)
    {
        return new BackgroundTask<T>(title, false).run(work, done, failed);
    }

    /**
     * Starts work the user can cancel. The work stops at its next progress report, and neither receiver is called then.
     *
     * @param <T> the result type
     * @param title what is shown while it runs
     * @param work the work, given a receiver for its progress
     * @param done receives the result on the event thread
     * @param failed receives what the work threw, on the event thread
     * @return the running task
     */
    public static <T> BackgroundTask<T> startCancellable(String title, Work<T> work, Consumer<T> done, Consumer<Throwable> failed)
    {
        return new BackgroundTask<T>(title, true).run(work, done, failed);
    }

    private BackgroundTask<T> run(Work<T> work, Consumer<T> done, Consumer<Throwable> failed)
    {
        post(title, 0, 0, false);
        SwingWorkers.run(() -> work.run(new Progress()), result -> finish(() -> done.accept(result)), failure -> finish(() -> report(failure, failed)));
        return this;
    }

    private void finish(Runnable outcome)
    {
        post(title, 0, 0, true);
        if (!cancelled)
        {
            outcome.run();
        }
    }

    private void report(Throwable failure, Consumer<Throwable> failed)
    {
        if (!(failure instanceof CancellationException))
        {
            ConsoleLogService.getInstance().error(title + " failed: " + Failures.describe(failure));
            failed.accept(failure);
        }
    }

    /** Asks the task to stop at its next progress report; does nothing to a task that cannot be cancelled. */
    public void cancel()
    {
        cancelled = cancellable;
    }

    /**
     * Reports whether the task was asked to stop.
     *
     * @return true once it was cancelled
     */
    public boolean isCancelled()
    {
        return cancelled;
    }

    private void report(int current, int total, String message)
    {
        if (cancelled)
        {
            throw new CancellationException(title);
        }
        long now = System.nanoTime();
        if (now - lastReport >= REPORT_INTERVAL_NANOS)
        {
            lastReport = now;
            post(message, current, total, false);
        }
    }

    private void post(String message, int current, int total, boolean finished)
    {
        EventBus.getInstance().post(new TaskProgressEvent(this, message, current, total, finished, cancellable ? this::cancel : null));
    }

    private final class Progress implements ProjectService.ProgressCallback
    {
        @Override
        public void onProgress(int current, int total, String message)
        {
            report(current, total, message);
        }

        @Override
        public boolean isCancelled()
        {
            return cancelled;
        }
    }

    /** The work of a task. */
    @FunctionalInterface
    public interface Work<T>
    {
        /**
         * Does the work, off the event thread.
         *
         * @param progress receives progress, and throws a cancellation exception once the task was cancelled
         * @return the result
         * @throws Exception if the work fails
         */
        T run(ProjectService.ProgressCallback progress) throws Exception;
    }
}
