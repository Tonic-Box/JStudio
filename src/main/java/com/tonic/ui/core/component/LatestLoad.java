package com.tonic.ui.core.component;

import com.tonic.service.ConsoleLogService;
import com.tonic.ui.core.SwingWorkers;

import javax.swing.Timer;
import java.util.function.Consumer;

/** Gets something off the event thread again and again, as when a filter follows what is typed. Only the newest result is shown. */
public final class LatestLoad
{

    private Load current;
    private Timer timer;

    /**
     * Starts to get something, in place of what is being got.
     *
     * @param <T> the type of the result
     * @param work gets it, off the event thread
     * @param show receives it on the event thread, unless another load was started meanwhile
     */
    public <T> void run(Load.Work<T> work, Consumer<T> show)
    {
        run(work, show, failure -> ConsoleLogService.getInstance().error(String.valueOf(failure)));
    }

    /**
     * Starts to get something, in place of what is being got.
     *
     * @param <T> the type of the result
     * @param work gets it, off the event thread
     * @param show receives it on the event thread, unless another load was started meanwhile
     * @param failed receives what the work threw on the event thread, unless another load was started meanwhile
     */
    public <T> void run(Load.Work<T> work, Consumer<T> show, Consumer<Throwable> failed)
    {
        cancel();
        Load load = new Load(false);
        current = load;
        SwingWorkers.run(() -> work.run(load), result ->
        {
            if (!load.isCancelled())
            {
                show.accept(result);
            }
        }, failure ->
        {
            if (!load.isCancelled())
            {
                failed.accept(failure);
            }
        });
    }

    /**
     * Does something once it was not asked for again for a while.
     *
     * @param delay the time to wait, in milliseconds
     * @param action is run on the event thread, unless the wait was started again or cancelled
     */
    public void later(int delay, Runnable action)
    {
        cancel();
        timer = new Timer(delay, e -> action.run());
        timer.setRepeats(false);
        timer.start();
    }

    /** Stops waiting and drops what is being got. */
    public void cancel()
    {
        if (timer != null)
        {
            timer.stop();
        }
        if (current != null)
        {
            current.cancel();
        }
    }
}
