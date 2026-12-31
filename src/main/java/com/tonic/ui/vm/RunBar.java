package com.tonic.ui.vm;

import com.tonic.service.vm.VmLimits;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.Icons;
import java.awt.FlowLayout;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;

/** The buttons that run and stop something in a VM, with the limits of the run and the time it has taken. */
public final class RunBar extends ThemedJPanel
{

    private static final int REFRESH_MILLIS = 100;
    private static final int DEEPEST = 100_000;
    private static final long MOST_INSTRUCTIONS = 1_000_000_000_000L;
    private static final int LIMIT_COLUMNS = 9;

    private final JButton runButton;
    private final JButton stopButton = new JButton("Stop", Icons.getIcon("stop"));
    private final JSpinner instructions;
    private final JSpinner callDepth;
    private final JLabel progress = new JLabel();
    private final Timer clock = new Timer(REFRESH_MILLIS, e -> showProgress());
    private volatile String step = "Running";
    private long started;
    private Runnable stop;
    private boolean ready;

    /**
     * Creates the bar with nothing to run yet.
     *
     * @param name the text of the button that runs
     * @param action is called when that button is pressed
     */
    public RunBar(String name, Runnable action)
    {
        super(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        VmLimits limits = VmLimits.saved();
        runButton = new JButton(name, Icons.getIcon("run"));
        instructions = new JSpinner(new SpinnerNumberModel(Long.valueOf(limits.getInstructions()), Long.valueOf(1), Long.valueOf(MOST_INSTRUCTIONS), Long.valueOf(1_000_000)));
        callDepth = new JSpinner(new SpinnerNumberModel(limits.getCallDepth(), 1, DEEPEST, 100));
        ((JSpinner.DefaultEditor) instructions.getEditor()).getTextField().setColumns(LIMIT_COLUMNS);
        instructions.setToolTipText("The run is stopped after this many instructions");
        callDepth.setToolTipText("Deeper calls throw a StackOverflowError");
        runButton.addActionListener(e -> action.run());
        stopButton.addActionListener(e -> stop());

        add(runButton);
        add(stopButton);
        add(new JLabel("Instruction limit:"));
        add(instructions);
        add(new JLabel("Call depth:"));
        add(callDepth);
        add(progress);
        showState();
    }

    /**
     * Says whether there is something to run.
     *
     * @param ready true to let the user run it
     */
    public void setReady(boolean ready)
    {
        this.ready = ready;
        showState();
    }

    /**
     * Tells whether a run goes on.
     *
     * @return true from the start of a run until its result was handed over
     */
    public boolean isRunning()
    {
        return stop != null;
    }

    /** Saves the limits as entered, for a run that is about to be prepared. */
    public void saveLimits()
    {
        new VmLimits((Integer) callDepth.getValue(), (Long) instructions.getValue()).save();
    }

    /**
     * Runs something in the background and lets the user stop it.
     *
     * @param <T> the type of the result
     * @param work what is run
     * @param stop makes the work end soon
     * @param done receives the result on the event thread
     * @param failed receives what the work threw
     */
    public <T> void run(Callable<T> work, Runnable stop, Consumer<T> done, Consumer<Throwable> failed)
    {
        this.stop = stop;
        this.started = System.currentTimeMillis();
        this.step = "Running";
        clock.start();
        showProgress();
        showState();
        SwingWorkers.run(work, result ->
        {
            finish();
            done.accept(result);
        }, failure ->
        {
            finish();
            failed.accept(failure);
        });
    }

    /**
     * Says what the run is doing; may be called from any thread.
     *
     * @param step the text shown before the time
     */
    public void report(String step)
    {
        this.step = step;
    }

    /** Asks the run to end; does nothing when there is none. */
    public void stop()
    {
        if (stop != null)
        {
            step = "Stopping";
            stopButton.setEnabled(false);
            stop.run();
        }
    }

    private void finish()
    {
        stop = null;
        clock.stop();
        progress.setText("");
        showState();
    }

    private void showProgress()
    {
        progress.setText(String.format("%s... %.1f s", step, (System.currentTimeMillis() - started) / 1000.0));
    }

    private void showState()
    {
        runButton.setEnabled(ready && !isRunning());
        stopButton.setEnabled(isRunning());
        instructions.setEnabled(!isRunning());
        callDepth.setEnabled(!isRunning());
    }
}
