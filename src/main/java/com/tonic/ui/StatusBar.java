package com.tonic.ui;

import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.event.EventBus;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.event.events.TaskProgressEvent;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSeparator;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Insets;
import java.util.LinkedHashMap;
import java.util.Map;

/** The window's bottom status bar: a message that clears after five seconds, cursor position, view mode, the progress of the running task and heap usage. */
public class StatusBar extends ThemedJPanel
{

    private final JLabel messageLabel;
    private final JLabel positionLabel;
    private final JLabel modeLabel;
    private final JLabel memoryLabel;
    private final JProgressBar progressBar;
    private final JButton cancelButton;
    private final JPanel progressPanel;
    private final Map<Object, TaskProgressEvent> tasks = new LinkedHashMap<>();
    private Runnable cancelTask;

    private final Timer memoryTimer;
    private Timer clearMessageTimer;

    /** Builds the bar, starts the two-second memory timer and subscribes to status message events. */
    public StatusBar()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        setPreferredSize(new Dimension(0, UIConstants.STATUSBAR_HEIGHT));
        setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()));

        JPanel leftPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_TINY));
        leftPanel.setOpaque(false);

        messageLabel = createLabel("");
        positionLabel = createLabel("Ready");
        modeLabel = createLabel("");

        leftPanel.add(messageLabel);
        leftPanel.add(createSeparator());
        leftPanel.add(positionLabel);

        progressBar = new JProgressBar();
        progressBar.setPreferredSize(new Dimension(320, 14));
        progressBar.setStringPainted(true);
        progressBar.setBorderPainted(false);

        JPanel centerPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 0, UIConstants.SPACING_SMALL));
        centerPanel.setOpaque(false);

        cancelButton = new JButton("Cancel");
        cancelButton.setFocusable(false);
        cancelButton.setMargin(new Insets(0, 6, 0, 6));
        cancelButton.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_SMALL));
        cancelButton.addActionListener(e -> cancelShownTask());

        progressPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, UIConstants.SPACING_SMALL, 0));
        progressPanel.setOpaque(false);
        progressPanel.setVisible(false);
        progressPanel.add(progressBar);
        progressPanel.add(cancelButton);
        centerPanel.add(progressPanel);

        JPanel rightPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_TINY));
        rightPanel.setOpaque(false);

        memoryLabel = createLabel("");
        rightPanel.add(modeLabel);
        rightPanel.add(createSeparator());
        rightPanel.add(memoryLabel);

        add(leftPanel, BorderLayout.WEST);
        add(centerPanel, BorderLayout.CENTER);
        add(rightPanel, BorderLayout.EAST);

        memoryTimer = new Timer(2000, e -> updateMemory());
        memoryTimer.start();
        updateMemory();

        EventBus.getInstance().register(StatusMessageEvent.class, this::handleStatusMessage);
        EventBus.getInstance().register(TaskProgressEvent.class, this::onTaskProgress);

        clearMessageTimer = new Timer(5000, e ->
        {
            messageLabel.setText("");
            clearMessageTimer.stop();
        });
        clearMessageTimer.setRepeats(false);
    }

    private JLabel createLabel(String text)
    {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", Boolean.TRUE);
        label.setForeground(JStudioTheme.getTextSecondary());
        label.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        return label;
    }

    private JSeparator createSeparator()
    {
        JSeparator sep = new JSeparator(SwingConstants.VERTICAL);
        sep.setPreferredSize(new Dimension(1, UIConstants.ICON_SIZE_SMALL));
        return sep;
    }

    private void handleStatusMessage(StatusMessageEvent event)
    {
        setMessage(event.getMessage(), event.getType());
    }

    /**
     * Shows an info message.
     *
     * @param message the text; null shows nothing
     */
    public void setMessage(String message)
    {
        setMessage(message, StatusMessageEvent.MessageType.INFO);
    }

    /**
     * Shows a message colored by its severity and restarts the clear timer.
     *
     * @param message the text; null shows nothing
     * @param type the severity, which picks the color
     */
    public void setMessage(String message, StatusMessageEvent.MessageType type)
    {
        messageLabel.setText(message);

        switch (type)
        {
            case WARNING:
                messageLabel.setForeground(JStudioTheme.getWarning());
                break;
            case ERROR:
                messageLabel.setForeground(JStudioTheme.getError());
                break;
            default:
                messageLabel.setForeground(JStudioTheme.getTextSecondary());
                break;
        }

        clearMessageTimer.restart();
    }

    /**
     * Sets the position label.
     *
     * @param position the text, such as "Line 42, Col 10"
     */
    public void setPosition(String position)
    {
        positionLabel.setText(position);
    }

    /**
     * Sets the mode label.
     *
     * @param mode the text, such as "Source" or "Bytecode"
     */
    public void setMode(String mode)
    {
        modeLabel.setText(mode);
    }

    private void onTaskProgress(TaskProgressEvent event)
    {
        if (event.isFinished())
        {
            tasks.remove(event.getSource());
        }
        else
        {
            tasks.put(event.getSource(), event);
        }
        showTask(tasks.values().stream().reduce((earlier, later) -> later).orElse(null));
    }

    private void showTask(TaskProgressEvent task)
    {
        progressPanel.setVisible(task != null);
        cancelTask = task == null ? null : task.getCancel();
        cancelButton.setVisible(cancelTask != null);
        if (task == null)
        {
            return;
        }
        boolean counted = task.getTotal() > 0;
        progressBar.setIndeterminate(!counted);
        progressBar.setMaximum(Math.max(1, task.getTotal()));
        progressBar.setValue(task.getCurrent());
        progressBar.setString(counted ? task.getMessage() + " (" + task.getCurrent() + "/" + task.getTotal() + ")" : task.getMessage());
    }

    private void cancelShownTask()
    {
        if (cancelTask != null)
        {
            cancelTask.run();
            cancelButton.setVisible(false);
        }
    }

    private void updateMemory()
    {
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long max = rt.maxMemory() / (1024 * 1024);
        memoryLabel.setText(used + " / " + max + " MB");

        double usage = (double) used / max;
        if (usage > 0.85)
        {
            memoryLabel.setForeground(JStudioTheme.getError());
        }
        else if (usage > 0.70)
        {
            memoryLabel.setForeground(JStudioTheme.getWarning());
        }
        else
        {
            memoryLabel.setForeground(JStudioTheme.getTextSecondary());
        }
    }
}
