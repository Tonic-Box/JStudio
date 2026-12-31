package com.tonic.ui.live;

import com.tonic.live.RemoteCall;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.util.Failures;
import lombok.Getter;

import javax.swing.JButton;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** The code a tool has running in the attached JVM, with a button that stops it. Use it on the event thread. */
public final class RemoteRuns
{

    @Getter
    private final JButton stopButton = new JButton("Stop");
    private final Consumer<String> output;
    private final Set<RemoteCall> running = new HashSet<>();

    /**
     * Creates the runs of a tool.
     *
     * @param output receives how each run ended, on the event thread
     */
    public RemoteRuns(Consumer<String> output)
    {
        this.output = output;
        stopButton.setEnabled(false);
        stopButton.setFocusable(false);
        stopButton.setToolTipText("Interrupt the code. Code that never waits and never checks for an interruption cannot be stopped");
        stopButton.addActionListener(e -> stopAll());
    }

    /**
     * Starts code, off the event thread.
     *
     * @param start starts it in the attached JVM
     */
    public void start(Callable<RemoteCall> start)
    {
        SwingWorkers.run(start, this::follow, failure -> output.accept(Failures.describe(failure)));
    }

    private void follow(RemoteCall call)
    {
        running.add(call);
        stopButton.setEnabled(true);
        SwingWorkers.run(call::await, result -> end(call, result.describe()), failure -> end(call, Failures.describe(failure)));
    }

    private void end(RemoteCall call, String outcome)
    {
        running.remove(call);
        stopButton.setEnabled(!running.isEmpty());
        output.accept(outcome);
    }

    private void stopAll()
    {
        List<RemoteCall> stopped = List.copyOf(running);
        SwingWorkers.run(() ->
        {
            for (RemoteCall call : stopped)
            {
                call.stop();
            }
            return stopped;
        }, done -> output.accept("Asked the code to stop."), failure -> output.accept("The code could not be stopped: " + Failures.describe(failure)));
    }
}
