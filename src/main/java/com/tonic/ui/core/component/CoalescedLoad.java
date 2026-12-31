package com.tonic.ui.core.component;

import com.tonic.service.ConsoleLogService;
import com.tonic.ui.core.SwingWorkers;

import javax.swing.Timer;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Gets something anew, off the event thread, each time it may have changed. However many changes follow each other, it is got a few times a second at most, and what is shown keeps up. */
public final class CoalescedLoad
{

    private static final int DELAY_MILLIS = 100;

    private final Timer delay = new Timer(DELAY_MILLIS, e -> start());
    private final Runnable load;
    private boolean loading;
    private boolean outdated;

    /**
     * Creates the load, which does nothing until something changes.
     *
     * @param <T> the type of the result
     * @param prepare is called on the event thread, where it can read what is asked for, and returns the work that gets it
     * @param show receives each result on the event thread
     */
    public <T> CoalescedLoad(Supplier<Callable<T>> prepare, Consumer<T> show)
    {
        delay.setRepeats(false);
        load = () -> SwingWorkers.run(prepare.get(), result ->
        {
            end();
            show.accept(result);
        }, failure ->
        {
            end();
            ConsoleLogService.getInstance().error(String.valueOf(failure));
        });
    }

    /** Tells that something changed. */
    public void changed()
    {
        if (!delay.isRunning())
        {
            delay.start();
        }
    }

    /**
     * Tells whether a newer result is on its way.
     *
     * @return true if what was shown last is out of date
     */
    public boolean isPending()
    {
        return loading || delay.isRunning();
    }

    private void start()
    {
        if (loading)
        {
            outdated = true;
            return;
        }
        loading = true;
        load.run();
    }

    private void end()
    {
        loading = false;
        if (outdated)
        {
            outdated = false;
            start();
        }
    }
}
