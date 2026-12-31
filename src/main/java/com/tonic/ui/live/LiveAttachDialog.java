package com.tonic.ui.live;

import com.tonic.service.live.LiveAttachService;
import com.tonic.live.AttachLauncher;
import com.tonic.live.LiveSession;
import com.tonic.service.OpenedProject;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.util.Failures;

import javax.swing.JDialog;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CancellationException;
import javax.swing.SwingUtilities;

/** The "Attach to Live JVM" dialog; it lists local JVMs and builds a project from the chosen one's loaded classes on a background worker. */
public final class LiveAttachDialog extends JDialog
{

    private final MainFrame mainFrame;
    private final DefaultListModel<AttachLauncher.JvmProcess> model = new DefaultListModel<>();
    private final JList<AttachLauncher.JvmProcess> list = new JList<>(model);
    private final JCheckBox includeJdk = new JCheckBox("Include the classes of Java itself");
    private final JProgressBar progress = new JProgressBar(0, 100);
    private final JLabel status = new JLabel("Select a running JVM to attach to.");
    private final JButton attachButton = new JButton("Attach");
    private volatile boolean closed;

    /**
     * Creates the modal dialog and starts listing local JVMs.
     *
     * @param mainFrame the window the dialog is modal to and that shows the project
     */
    public LiveAttachDialog(MainFrame mainFrame)
    {
        super(mainFrame, "Attach to Live JVM", true);
        this.mainFrame = mainFrame;
        setLayout(new BorderLayout(8, 8));

        list.setVisibleRowCount(10);
        add(new ThemedJScrollPane(list), BorderLayout.CENTER);

        JPanel north = new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton refreshList = new JButton("Refresh list");
        refreshList.addActionListener(e -> reloadJvmList());
        north.add(refreshList);
        north.add(includeJdk);
        add(north, BorderLayout.NORTH);

        JPanel south = new JPanel(new BorderLayout(8, 4));
        progress.setStringPainted(true);
        south.add(status, BorderLayout.NORTH);
        south.add(progress, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton cancel = new JButton("Close");
        cancel.addActionListener(e -> dispose());
        attachButton.addActionListener(e -> doAttach());
        buttons.add(attachButton);
        buttons.add(cancel);
        south.add(buttons, BorderLayout.SOUTH);
        add(south, BorderLayout.SOUTH);

        setPreferredSize(new Dimension(560, 380));
        pack();
        setLocationRelativeTo(mainFrame);
        reloadJvmList();
    }

    private void reloadJvmList()
    {
        status.setText("Looking for JVMs...");
        SwingWorkers.run(AttachLauncher::listJvms, this::showJvms, failure -> status.setText("The JVMs cannot be listed: " + Failures.describe(failure)));
    }

    private void showJvms(List<AttachLauncher.JvmProcess> jvms)
    {
        String self = String.valueOf(ProcessHandle.current().pid());
        model.clear();
        jvms.stream().filter(jvm -> !jvm.getId().equals(self)).forEach(model::addElement);
        status.setText(model.isEmpty() ? "No other JVM runs on this computer." : "Select a JVM and Attach.");
    }

    private void doAttach()
    {
        AttachLauncher.JvmProcess target = list.getSelectedValue();
        if (target == null)
        {
            status.setText("Select a JVM first.");
            return;
        }
        mainFrame.getProjectLifecycle().leaveProject(() -> attachTo(target.getId()));
    }

    private void attachTo(String pid)
    {
        mainFrame.getLiveTools().detach();
        attachButton.setEnabled(false);
        progress.setIndeterminate(true);
        status.setText("Attaching to pid " + pid + "...");
        boolean withPlatform = includeJdk.isSelected();
        SwingWorkers.run(() -> read(pid, withPlatform), this::show, this::showFailure);
    }

    private LiveProject read(String pid, boolean withPlatform) throws Exception
    {
        LiveSession session = LiveAttachService.getInstance().connect(pid);
        try
        {
            return LiveProject.read(session, withPlatform, this::report);
        }
        catch (IOException | RuntimeException e)
        {
            session.close();
            throw e;
        }
    }

    private void report(int current, int total, String message)
    {
        if (closed)
        {
            throw new CancellationException();
        }
        SwingUtilities.invokeLater(() -> showProgress(current, total, message));
    }

    private void showProgress(int current, int total, String message)
    {
        progress.setIndeterminate(false);
        progress.setMaximum(Math.max(1, total));
        progress.setValue(current);
        status.setText(message + "  (" + current + "/" + total + ")");
    }

    private void show(LiveProject attached)
    {
        if (closed)
        {
            attached.getSession().close();
            return;
        }
        mainFrame.getProjectLifecycle().replace(OpenedProject.of(attached.getProject()));
        LiveAttachService.getInstance().adopt(attached);
        dispose();
    }

    private void showFailure(Throwable failure)
    {
        if (closed)
        {
            return;
        }
        progress.setIndeterminate(false);
        attachButton.setEnabled(true);
        String reason = Failures.describe(failure);
        status.setText("Attach failed: " + reason);
        JOptionPane.showMessageDialog(this, reason, "Attach failed", JOptionPane.ERROR_MESSAGE);
    }

    @Override
    public void dispose()
    {
        closed = true;
        super.dispose();
    }
}
