package com.tonic.ui.debug;

import com.tonic.event.EventBus;
import com.tonic.event.events.DebugSessionEvent;
import com.tonic.model.CodePlace;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugFrame;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.DebugStop;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.debug.DebugThread;
import com.tonic.service.debug.Trace;
import com.tonic.service.debug.Variable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTextArea;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;

import javax.swing.DefaultComboBoxModel;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JToggleButton;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/** Shows and moves the debugged program, whether it runs in JStudio's own VM or in another JVM: its call stack, its variables, its code, the breakpoints and what it printed. */
public final class DebuggerPanel extends ThemedJPanel
{
    /** The name of the tab the panel is shown in. */
    public static final String TITLE = "Debugger";

    private static final int QUICK_STEP_MILLIS = 150;

    private final transient DebugCommands commands;
    private final JButton resume = new JButton("Resume", Icons.getIcon("run"));
    private final JButton pause = new JButton("Pause");
    private final JButton stop = new JButton("Stop", Icons.getIcon("stop"));
    private final JButton into = new JButton("Step Into");
    private final JButton over = new JButton("Step Over");
    private final JButton out = new JButton("Step Out");
    private final JButton instruction = new JButton("Step Instruction");
    private final JToggleButton record = new JToggleButton("Record");
    private final JButton export = new JButton("Export Trace...");
    private final JComboBox<DebugSession> sessions = new JComboBox<>();
    private final JComboBox<DebugThread> threads = new JComboBox<>();
    private final JLabel status = new JLabel();

    private final DefaultListModel<DebugFrame> frames = new DefaultListModel<>();
    private final JList<DebugFrame> callStack = new JList<>(frames);
    private final VariablesTree variables = new VariablesTree(this::readFrame);
    private final MethodCodeView code = new MethodCodeView();
    private final ThemedJTextArea output = new ThemedJTextArea();
    private final JTabbedPane tabs = new JTabbedPane();
    private final Timer moving = new Timer(QUICK_STEP_MILLIS, event -> showMoving());
    private transient DebugSession shown;
    private transient CodePlace shownMethod;
    private boolean filling;

    /**
     * Creates the panel, which follows the debugging sessions from now on.
     *
     * @param commands moves the program and shows places in the editors
     */
    public DebuggerPanel(DebugCommands commands)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.commands = commands;
        add(createToolbar(), BorderLayout.NORTH);
        add(createBody(), BorderLayout.CENTER);
        moving.setRepeats(false);
        listen();
        EventBus.getInstance().register(DebugSessionEvent.class, event -> refresh());
        refresh();
    }

    private Component createToolbar()
    {
        ThemedJPanel bar = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 4, 2));
        for (JButton button : new JButton[]{resume, pause, stop, into, over, out, instruction})
        {
            button.setFocusable(false);
            bar.add(button);
        }
        record.setFocusable(false);
        export.setFocusable(false);
        bar.add(record);
        bar.add(export);
        bar.add(sessions);
        bar.add(status);
        resume.setToolTipText("Run to the next breakpoint (F9)");
        pause.setToolTipText("Stop the program where it is");
        into.setToolTipText("Run to the next line, or into a method it calls (F7)");
        over.setToolTipText("Run to the next line (F8)");
        out.setToolTipText("Run until the method has returned (Shift+F8)");
        instruction.setToolTipText("Run one bytecode instruction");
        record.setToolTipText("Record every instruction the program runs, up to " + Trace.MOST_STEPS + ", which makes it slow");
        return bar;
    }

    private Component createBody()
    {
        callStack.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        callStack.setCellRenderer(new FrameRenderer());
        ThemedJPanel stack = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        stack.add(threads, BorderLayout.NORTH);
        stack.add(new ThemedJScrollPane(callStack), BorderLayout.CENTER);

        output.setEditable(false);
        tabs.addTab("Bytecode", code);
        tabs.addTab("Breakpoints", new BreakpointsPanel(commands::show));
        tabs.addTab("Output", new ThemedJScrollPane(output));

        JSplitPane right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new ThemedJScrollPane(variables), tabs);
        right.setResizeWeight(0.5);
        JSplitPane all = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, stack, right);
        all.setResizeWeight(0.25);
        return all;
    }

    private void listen()
    {
        resume.addActionListener(event -> commands.resume());
        pause.addActionListener(event -> shown.pause());
        stop.addActionListener(event -> shown.close());
        into.addActionListener(event -> commands.step(Move.INTO));
        over.addActionListener(event -> commands.step(Move.OVER));
        out.addActionListener(event -> commands.step(Move.OUT));
        instruction.addActionListener(event -> commands.step(Move.INSTRUCTION));
        record.addActionListener(event -> setRecording(record.isSelected()));
        export.addActionListener(event -> exportTrace());
        sessions.addActionListener(event ->
        {
            if (!filling)
            {
                DebugService.getInstance().setCurrent((DebugSession) sessions.getSelectedItem());
            }
        });
        threads.addActionListener(event ->
        {
            if (!filling)
            {
                shown.select((DebugThread) threads.getSelectedItem());
            }
        });
        callStack.addListSelectionListener(event ->
        {
            if (!filling && !event.getValueIsAdjusting() && callStack.getSelectedValue() != null)
            {
                showCode(callStack.getSelectedValue());
                readFrame();
            }
        });
    }

    private void refresh()
    {
        DebugSession before = shown;
        shown = DebugService.getInstance().getCurrent();
        listSessions();
        if (shown == null)
        {
            moving.stop();
            showNothing("No program is debugged. Set a breakpoint and run a class, or choose Debug Method.");
        }
        else if (shown.isPaused())
        {
            moving.stop();
            showPaused();
        }
        else if (shown.isEnded())
        {
            moving.stop();
            showNothing(shown.getEnding());
        }
        else if (shown != before)
        {
            showMoving();
        }
        else if (!moving.isRunning())
        {
            moving.start();
        }
    }

    private void listSessions()
    {
        filling = true;
        sessions.setModel(new DefaultComboBoxModel<>(DebugService.getInstance().getSessions().toArray(new DebugSession[0])));
        sessions.setSelectedItem(shown);
        sessions.setVisible(sessions.getItemCount() > 1);
        filling = false;
    }

    private void showPaused()
    {
        DebugStop.Reason reason = shown.getReason();
        List<DebugFrame> stack = shown.getFrames();
        if (reason == null)
        {
            return;
        }
        filling = true;
        frames.clear();
        frames.addAll(stack);
        threads.setModel(new DefaultComboBoxModel<>(shown.getThreads().toArray(new DebugThread[0])));
        threads.setSelectedItem(shown.getThread());
        threads.setVisible(threads.getItemCount() > 1);
        filling = false;

        status.setText(reason == DebugStop.Reason.BREAKPOINT ? shown + ": stopped at a breakpoint" : shown + ": paused");
        showOutput();
        updateButtons();
        if (stack.isEmpty())
        {
            clearFrame();
        }
        else
        {
            callStack.setSelectedIndex(0);
        }
    }

    private void showMoving()
    {
        if (shown != null && !shown.isPaused() && !shown.isEnded())
        {
            showNothing(shown + ": running");
        }
    }

    private void showNothing(String text)
    {
        filling = true;
        frames.clear();
        threads.setVisible(false);
        filling = false;
        clearFrame();
        status.setText(text);
        showOutput();
        updateButtons();
    }

    private void clearFrame()
    {
        variables.clear();
        shownMethod = null;
        DebugService.getInstance().show(null, List.of());
    }

    private void showOutput()
    {
        String printed = shown == null ? null : shown.getOutput();
        String text = printed == null ? "" : printed;
        if (!text.equals(output.getText()))
        {
            output.setText(text);
        }
        tabs.setEnabledAt(tabs.getTabCount() - 1, printed != null);
    }

    private void updateButtons()
    {
        boolean open = shown != null && !shown.isEnded();
        boolean paused = open && shown.isPaused();
        for (JButton button : new JButton[]{resume, into, over, out, instruction})
        {
            button.setEnabled(paused);
        }
        pause.setEnabled(open && !paused);
        stop.setEnabled(open);
        stop.setText(shown == null || shown.getTarget().endsWhenClosed() ? "Stop" : "Disconnect");
        record.setEnabled(open);
        record.setSelected(open && shown.isRecording());
        export.setEnabled(shown != null && shown.getTrace() != null && (paused || shown.isEnded()));
    }

    private void showCode(DebugFrame frame)
    {
        if (frame.isOfCurrentCode())
        {
            commands.show(frame.getPlace());
        }
    }

    private void readFrame()
    {
        DebugFrame frame = callStack.getSelectedValue();
        DebugSession session = shown;
        if (frame == null || !session.isPaused())
        {
            return;
        }
        CompletableFuture<List<Variable>> operands = session.getTarget().hasOperandStack() ? session.operandsOf(frame) : CompletableFuture.completedFuture(null);
        session.variablesOf(frame).thenCombine(operands, (values, stack) -> (Runnable) () -> showFrame(session, frame, values, stack)).thenAccept(SwingUtilities::invokeLater).exceptionally(this::fail);
        session.methodOf(frame).thenAccept(method -> SwingUtilities.invokeLater(() -> code.show(method, frame))).exceptionally(this::fail);
    }

    private Void fail(Throwable failure)
    {
        Throwable cause = failure.getCause() == null ? failure : failure.getCause();
        if (!(cause instanceof CancellationException))
        {
            SwingUtilities.invokeLater(() -> status.setText("The variables cannot be read: " + Failures.describe(cause)));
        }
        return null;
    }

    private void showFrame(DebugSession session, DebugFrame frame, List<Variable> values, List<Variable> stack)
    {
        if (session != shown || callStack.getSelectedValue() != frame)
        {
            return;
        }
        if (shownMethod == null || !shownMethod.getMethod().equals(frame.getPlace().getMethod()))
        {
            variables.forgetValues();
        }
        shownMethod = frame.getPlace();
        variables.show(session, values, stack);
        DebugService.getInstance().show(frame, values);
    }

    private void setRecording(boolean on)
    {
        shown.setRecording(on);
        updateButtons();
    }

    private void exportTrace()
    {
        Trace trace = shown.getTrace();
        FileExports.saveText(this, "Export Trace", "trace.txt", "Text files", List.of("txt"), file -> trace.write(), file -> FileExports.showWritten(this, "Export Trace", file));
    }

    /** Names an activation by its class, method and instruction. */
    private static final class FrameRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected, boolean focused)
        {
            super.getListCellRendererComponent(list, value, index, selected, focused);
            DebugFrame frame = (DebugFrame) value;
            CodePlace place = frame.getPlace();
            String owner = place.getMethod().getOwner();
            boolean own = ProjectService.getInstance().getCurrentProject().isUserClass(owner);
            setText(DescriptorParser.extractSimpleName(owner) + "." + place.getMethod().getName() + " @" + place.getOffset() + (own && !frame.isOfCurrentCode() ? " (replaced code)" : ""));
            setToolTipText(owner.replace('/', '.') + "." + place.getMethod().getName() + "(" + DescriptorParser.formatMethodParams(place.getMethod().getDescriptor()) + ")");
            if (!selected && !own)
            {
                setForeground(JStudioTheme.getTextSecondary());
            }
            return this;
        }
    }
}
