package com.tonic.ui.live.recorder;

import com.tonic.live.protocol.LiveProtocol;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.file.FileDialogs;
import com.tonic.ui.live.LiveTools;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/** The Flight Recorder tool for a JFR-capable attached JVM: starts, stops and snapshots recordings, then saves or analyzes the captured files. */
public final class LiveRecorderPanel extends ThemedJPanel
{

    private enum Profile
    {
        PROFILE("Profile (detailed)", "profile"),
        DEFAULT("Default (low overhead)", "default");

        private final String label;
        private final String config;

        Profile(String label, String config)
        {
            this.label = label;
            this.config = config;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final JComboBox<Profile> profileCombo = new JComboBox<>(Profile.values());
    private final JCheckBox cpu = new JCheckBox("CPU", true);
    private final JCheckBox alloc = new JCheckBox("Allocations", true);
    private final JCheckBox locks = new JCheckBox("Locks");
    private final JCheckBox exceptions = new JCheckBox("Exceptions");
    private final JButton startButton = new JButton("Start", Icons.getIcon("run"));
    private final JButton stopButton = new JButton("Stop");
    private final JButton snapshotButton = new JButton("Snapshot");
    private final JLabel statusLabel = new JLabel("Idle.");

    private final DefaultListModel<CapturedRecording> captured = new DefaultListModel<>();
    private final JList<CapturedRecording> capturedList = new JList<>(captured);
    private final JButton saveAsButton = new JButton("Save As...");
    private final JButton clearButton = new JButton("Clear");

    private final JButton analyzeButton = new JButton("Analyze");

    private final Timer clock = new Timer(1000, e -> tickClock());
    private final LiveTools tools;
    private LiveProject live;
    private long startNanos;
    private boolean recording;

    /**
     * Builds the recorder controls and captured-recordings list.
     *
     * @param tools opens recordings for analysis
     */
    public LiveRecorderPanel(LiveTools tools)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.tools = tools;

        add(buildControls(), BorderLayout.NORTH);
        add(buildCapturedList(), BorderLayout.CENTER);
        add(buildActions(), BorderLayout.SOUTH);

        startButton.addActionListener(e -> start());
        stopButton.addActionListener(e -> stop());
        snapshotButton.addActionListener(e -> snapshot());
        analyzeButton.addActionListener(e -> analyzeSelected());
        saveAsButton.addActionListener(e -> saveSelectedAs());
        clearButton.addActionListener(e -> clearCaptured());
        capturedList.addListSelectionListener(e -> updateButtons());
        capturedList.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    analyzeSelected();
                }
            }
        });

        updateButtons();
    }

    private ThemedJPanel buildControls()
    {
        ThemedJPanel panel = new ThemedJPanel(BackgroundStyle.PRIMARY, null);
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));

        ThemedJPanel profileRow = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 6, 2));
        JLabel profileLabel = new JLabel("Profile:");
        profileLabel.setForeground(JStudioTheme.getTextSecondary());
        profileRow.add(profileLabel);
        profileRow.add(profileCombo);

        ThemedJPanel eventRow = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 6, 0));
        for (JCheckBox box : new JCheckBox[]{cpu, alloc, locks, exceptions})
        {
            box.setOpaque(false);
            box.setFocusable(false);
            eventRow.add(box);
        }

        ThemedJPanel buttonRow = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 6, 2));
        for (JButton button : new JButton[]{startButton, stopButton, snapshotButton})
        {
            button.setFocusable(false);
            buttonRow.add(button);
        }

        ThemedJPanel statusRow = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 6, 2));
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        statusLabel.setFont(JStudioTheme.getUIFont(11));
        statusRow.add(statusLabel);

        panel.add(profileRow);
        panel.add(eventRow);
        panel.add(buttonRow);
        panel.add(statusRow);
        return panel;
    }

    private ThemedJScrollPane buildCapturedList()
    {
        capturedList.setFont(JStudioTheme.getUIFont(12));
        return new ThemedJScrollPane(capturedList);
    }

    private ThemedJPanel buildActions()
    {
        ThemedJPanel panel = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 6, 2));
        for (JButton button : new JButton[]{analyzeButton, saveAsButton, clearButton})
        {
            button.setFocusable(false);
            panel.add(button);
        }
        analyzeButton.setToolTipText("Open the selected recording in the analysis window (or double-click it)");
        return panel;
    }

    private void analyzeSelected()
    {
        CapturedRecording rec = capturedList.getSelectedValue();
        if (rec != null)
        {
            tools.showRecording(rec.file, rec.names.toProject());
        }
    }

    private void start()
    {
        LiveProject started = live;
        String config = ((Profile) Objects.requireNonNull(profileCombo.getSelectedItem())).config;
        int mask = categoryMask();
        setBusy("Starting recording...");
        SwingWorkers.run(() ->
        {
            started.getSession().startRecording(config, mask, 0);
            return started;
        }, ignored ->
        {
            if (live == started)
            {
                recording = true;
                startNanos = System.nanoTime();
                clock.start();
                tickClock();
                updateButtons();
            }
        }, failure -> showFailure("Start", failure));
    }

    private void stop()
    {
        LiveProject stopped = live;
        setBusy("Stopping...");
        SwingWorkers.run(stopped.getSession()::stopRecording, path ->
        {
            if (live == stopped)
            {
                recording = false;
                clock.stop();
            }
            addCaptured(path, stopped.getNames());
            updateButtons();
        }, failure -> showFailure("Stop", failure));
    }

    private void snapshot()
    {
        LiveProject recorded = live;
        setBusy("Taking a snapshot...");
        SwingWorkers.run(recorded.getSession()::snapshotRecording, path ->
        {
            addCaptured(path, recorded.getNames());
            updateButtons();
        }, failure -> showFailure("Snapshot", failure));
    }

    private void showFailure(String action, Throwable failure)
    {
        clock.stop();
        updateButtons();
        statusLabel.setText(action + " failed: " + Failures.describe(failure));
    }

    private void addCaptured(String path, LiveNames names)
    {
        File file = new File(path);
        file.deleteOnExit();
        CapturedRecording rec = new CapturedRecording(file, names, LocalTime.now().format(TIME), file.length());
        captured.addElement(rec);
        capturedList.setSelectedValue(rec, true);
        statusLabel.setText("Captured " + rec.file.getName() + " (" + humanBytes(rec.size) + ").");
    }

    private void saveSelectedAs()
    {
        CapturedRecording rec = capturedList.getSelectedValue();
        if (rec == null)
        {
            return;
        }
        File file = FileDialogs.save(this, "Save Recording", rec.file.getName(), "Flight Recorder files", "jfr");
        if (file == null)
        {
            return;
        }
        statusLabel.setText("Saving " + file.getName() + "...");
        SwingWorkers.run(() -> Files.copy(rec.file.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING), saved -> statusLabel.setText("Saved to " + file.getName() + "."), failure ->
        {
            statusLabel.setText("Not saved.");
            JOptionPane.showMessageDialog(this, "Could not save: " + Failures.describe(failure), "Save failed", JOptionPane.ERROR_MESSAGE);
        });
    }

    private void clearCaptured()
    {
        for (int i = 0; i < captured.size(); i++)
        {
            try
            {
                Files.deleteIfExists(captured.get(i).file.toPath());
            }
            catch (IOException ignored)
            {
            }
        }
        captured.clear();
        updateButtons();
    }

    private int categoryMask()
    {
        int mask = 0;
        if (cpu.isSelected())
        {
            mask |= LiveProtocol.JFR_CAT_CPU;
        }
        if (alloc.isSelected())
        {
            mask |= LiveProtocol.JFR_CAT_ALLOC;
        }
        if (locks.isSelected())
        {
            mask |= LiveProtocol.JFR_CAT_LOCKS;
        }
        if (exceptions.isSelected())
        {
            mask |= LiveProtocol.JFR_CAT_EXCEPTIONS;
        }
        return mask;
    }

    private void setBusy(String text)
    {
        statusLabel.setText(text);
        startButton.setEnabled(false);
        stopButton.setEnabled(false);
        snapshotButton.setEnabled(false);
    }

    private void updateButtons()
    {
        boolean canStart = live != null && !recording;
        startButton.setEnabled(canStart);
        stopButton.setEnabled(recording);
        snapshotButton.setEnabled(recording);
        profileCombo.setEnabled(canStart);
        for (JCheckBox box : new JCheckBox[]{cpu, alloc, locks, exceptions})
        {
            box.setEnabled(canStart);
        }
        boolean hasSelection = capturedList.getSelectedValue() != null;
        analyzeButton.setEnabled(hasSelection);
        saveAsButton.setEnabled(hasSelection);
        clearButton.setEnabled(!captured.isEmpty());
        if (recording)
        {
            clock.start();
        }
    }

    private void tickClock()
    {
        long seconds = (System.nanoTime() - startNanos) / 1_000_000_000L;
        statusLabel.setText(String.format("Recording  %d:%02d", seconds / 60, seconds % 60));
    }

    /**
     * Records another JVM from now on.
     *
     * @param live the JVM and its project, or null for none
     */
    public void setLive(LiveProject live)
    {
        this.live = live;
        clock.stop();
        recording = false;
        statusLabel.setText(live == null ? "Not attached." : "Idle.");
        updateButtons();
    }

    /**
     * Reports whether recordings were made that are still listed.
     *
     * @return true if there are any
     */
    public boolean hasRecordings()
    {
        return !captured.isEmpty();
    }

    private static String humanBytes(long bytes)
    {
        if (bytes < 1024)
        {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024)
        {
            return Math.round(kb) + " KB";
        }
        return String.format("%.1f MB", kb / 1024.0);
    }

    private static final class CapturedRecording
    {
        private final File file;
        private final LiveNames names;
        private final String time;
        private final long size;

        CapturedRecording(File file, LiveNames names, String time, long size)
        {
            this.file = file;
            this.names = names;
            this.time = time;
            this.size = size;
        }

        @Override
        public String toString()
        {
            return time + "   " + file.getName() + "   (" + humanBytes(size) + ")";
        }
    }
}
