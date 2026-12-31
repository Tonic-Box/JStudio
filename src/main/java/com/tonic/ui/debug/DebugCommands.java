package com.tonic.ui.debug;

import com.sun.jdi.VirtualMachine;
import com.tonic.event.EventBus;
import com.tonic.event.events.DebugSessionEvent;
import com.tonic.live.debug.DebugConnector;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.ProjectModel;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.DebugStop;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.debug.SourceLines;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.ui.editor.EditorTab;
import com.tonic.ui.editor.ViewMode;
import com.tonic.service.live.LiveAttachService;
import com.tonic.util.Failures;

import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.FlowLayout;

/** What the user can make the debugged program do. Steps go by the lines of the source, or by single instructions while the editor in front shows bytecode. */
public final class DebugCommands
{
    private final MainFrame mainFrame;
    private DebugSession shown;

    /**
     * Creates the commands of a main window.
     *
     * @param mainFrame the window whose editors show where the program stands
     */
    public DebugCommands(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /** Opens the Debugger tab whenever a program stops by itself. */
    public void listen()
    {
        EventBus.getInstance().register(DebugSessionEvent.class, event -> openPanel());
    }

    private void openPanel()
    {
        DebugSession paused = DebugService.getInstance().getPaused();
        DebugStop.Reason reason = paused == null ? null : paused.getReason();
        if (reason != null && (reason != DebugStop.Reason.STEP || paused != shown))
        {
            shown = paused;
            mainFrame.getSidePanel().openDebugger();
        }
    }

    /** Asks for the address of a JVM that waits for a debugger and connects to it. */
    public void connect()
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        JTextField host = new JTextField("127.0.0.1", 16);
        JTextField port = new JTextField("5005", 6);
        JPanel address = new JPanel(new FlowLayout(FlowLayout.LEFT));
        address.add(new JLabel("Host:"));
        address.add(host);
        address.add(new JLabel("Port:"));
        address.add(port);
        if (JOptionPane.showConfirmDialog(mainFrame, address, "Connect Debugger", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
        {
            return;
        }
        String where = host.getText().trim() + ":" + port.getText().trim();
        BackgroundTask.start("Connecting to " + where, progress ->
        {
            VirtualMachine jvm = DebugConnector.attach(host.getText().trim(), Integer.parseInt(port.getText().trim()));
            return DebugService.getInstance().open(jvm, where, namesFor(project));
        }, session -> ConsoleLogService.getInstance().info("The debugger is connected to " + where + "."), failure -> mainFrame.showWarning("The debugger cannot be connected to " + where + ": " + Failures.describe(failure)));
    }

    private static LiveNames namesFor(ProjectModel project)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        return live == null ? new LiveNames(project) : live.getNames();
    }

    /** @return whether a program is paused or on its way to the end of a step */
    public boolean isStanding()
    {
        DebugSession session = DebugService.getInstance().getCurrent();
        return session != null && (session.isPaused() || session.getState() == DebugSession.State.STEPPING);
    }

    /** Lets the paused program go on. */
    public void resume()
    {
        DebugSession paused = DebugService.getInstance().getPaused();
        if (paused != null)
        {
            paused.resume();
        }
    }

    /**
     * Lets the paused program make a step. A program that is still busy with the last one is left alone.
     *
     * @param move how far to go
     */
    public void step(Move move)
    {
        DebugSession paused = DebugService.getInstance().getPaused();
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (paused == null || project == null)
        {
            return;
        }
        EditorTab front = mainFrame.getEditorPanel().getCurrentTab();
        boolean byInstruction = move == Move.INSTRUCTION || front != null && front.getViewMode() == ViewMode.BYTECODE;
        if (byInstruction || move == Move.OUT)
        {
            paused.step(move);
        }
        else
        {
            paused.step(move, place -> SourceLines.around(project, place));
        }
    }

    void show(CodePlace place)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        String owner = place.getMethod().getOwner();
        ClassEntryModel shown = project == null || !project.isUserClass(owner) ? null : project.getClass(owner);
        if (shown != null)
        {
            mainFrame.getEditorPanel().showPlace(shown, place);
        }
    }
}
