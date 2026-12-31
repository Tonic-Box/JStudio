package com.tonic.ui.bottom;

import com.tonic.event.events.ScriptConsoleEvent;
import com.tonic.service.LogLevel;
import com.tonic.ui.console.OutputPane;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.constants.UIConstants;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;

/** Shows what a script writes while it runs and how it ended, and can stop it. */
public final class ScriptConsolePanel extends ThemedJPanel
{

    private final OutputPane output = new OutputPane();
    private final JLabel status = new JLabel("Ready");
    private final JButton stopButton = new JButton("Stop");
    private transient Runnable stop;

    /** Creates an empty console. */
    public ScriptConsolePanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());

        JButton clearButton = new JButton("Clear");
        clearButton.addActionListener(event -> output.clear());
        stopButton.setEnabled(false);
        stopButton.addActionListener(event -> stop());
        status.setMinimumSize(new Dimension(0, 0));

        ThemedJPanel buttons = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY));
        buttons.add(stopButton);
        buttons.add(clearButton);
        ThemedJPanel top = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout(UIConstants.SPACING_SMALL, 0));
        top.add(buttons, BorderLayout.WEST);
        top.add(status, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(new ThemedJScrollPane(output), BorderLayout.CENTER);
    }

    private void stop()
    {
        stopButton.setEnabled(false);
        status.setText("Stopping...");
        stop.run();
    }

    /**
     * Shows one event of a run; may be called from any thread.
     *
     * @param event the event
     */
    public void show(ScriptConsoleEvent event)
    {
        switch (event.getKind())
        {
            case STARTED:
                output.clear();
                output.appendLine(LogLevel.DEBUG, event.getText());
                SwingUtilities.invokeLater(() -> showRunning(event.getStop()));
                break;
            case PROGRESS:
                SwingUtilities.invokeLater(() -> showProgress(event.getText()));
                break;
            case MESSAGE:
                output.appendLine(event.getLevel(), event.getText());
                break;
            case ENDED:
                output.appendLine(LogLevel.DEBUG, event.getText());
                SwingUtilities.invokeLater(() -> showEnded(event.getText(), event.getStop()));
                break;
        }
    }

    private void showRunning(Runnable stopping)
    {
        stop = stopping;
        stopButton.setEnabled(true);
        status.setText("Running...");
    }

    private void showProgress(String text)
    {
        if (stopButton.isEnabled())
        {
            status.setText(text);
        }
    }

    private void showEnded(String text, Runnable stopping)
    {
        if (stop == stopping)
        {
            stop = null;
            stopButton.setEnabled(false);
            status.setText(text);
        }
    }
}
