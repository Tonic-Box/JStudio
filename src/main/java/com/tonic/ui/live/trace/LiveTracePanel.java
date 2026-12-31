package com.tonic.ui.live.trace;

import com.tonic.live.protocol.LiveEvent;
import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.service.live.LiveProject;
import com.tonic.service.live.trace.CallLog;
import com.tonic.service.live.trace.TracedCall;
import com.tonic.ui.core.component.CoalescedLoad;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTextArea;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Settings;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/** The calls of the traced methods as they come, where double-clicking one opens the method. */
public final class LiveTracePanel extends ThemedJPanel
{

    private static final int DEEPEST_INDENT = 40;

    private final LiveProject live;
    private final TraceActions actions;
    private final Consumer<Symbol> opener;
    private final CallText text;
    private final CallLog log = new CallLog();
    private final CoalescedLoad refresh = new CoalescedLoad(() -> log::getCalls, this::show);
    private final ResultsTable<TracedCall> table;
    private final ThemedJTextArea details = new ThemedJTextArea();
    private final JTextField filterField = new JTextField(16);
    private final JToggleButton hold = new JToggleButton("Hold");
    private final JButton stop = new JButton("Stop Tracing", Icons.getIcon("stop"));
    private final JSpinner mostInSecond = new JSpinner(new SpinnerNumberModel(Settings.getInstance().getTracedCallsPerSecond(), 1, Settings.MOST_TRACED_CALLS_PER_SECOND, 100));
    private final JLabel status = new JLabel();
    private boolean ended;

    /**
     * Builds the list of the calls, which is empty.
     *
     * @param live the JVM and its project
     * @param actions start and stop to trace
     * @param opener goes to a method of the project
     */
    public LiveTracePanel(LiveProject live, TraceActions actions, Consumer<Symbol> opener)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.live = live;
        this.actions = actions;
        this.opener = opener;
        this.text = new CallText(live.getNames());
        this.table = new ResultsTable<>(List.of(
                ResultsColumn.text("Time", 90, CallText::timeOf),
                ResultsColumn.text("Thread", 100, call -> call.getStart().getThread()),
                ResultsColumn.sorted("Method", 220, call -> "  ".repeat(Math.min(call.getStart().getDepth(), DEEPEST_INDENT)) + text.methodOf(call), Comparator.comparing(text::methodOf, String.CASE_INSENSITIVE_ORDER), this::styleMethod),
                ResultsColumn.text("Arguments", 220, text::argumentsOf),
                ResultsColumn.text("Result", 160, text::resultOf, (cell, call) -> cell.setForeground(hasThrown(call) ? JStudioTheme.getError() : JStudioTheme.getTextPrimary())),
                ResultsColumn.sorted("ms", 60, CallText::millisecondsOf, Comparator.comparingLong(LiveTracePanel::nanosOf), (cell, call) -> cell.setHorizontalAlignment(SwingConstants.TRAILING))));

        table.onOpened(call -> opener.accept(Symbol.of(text.memberOf(call))));
        table.onSelected(this::describe);
        table.onArranged(this::followEnd);
        table.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mousePressed(MouseEvent e)
            {
                showMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                showMenu(e);
            }
        });
        details.setEditable(false);
        details.setLineWrap(true);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new ThemedJScrollPane(table), new ThemedJScrollPane(details));
        split.setResizeWeight(0.75);
        split.setBorder(null);
        add(createControls(), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        ThemedJPanel south = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 2));
        status.setForeground(JStudioTheme.getTextSecondary());
        south.add(status);
        add(south, BorderLayout.SOUTH);

        live.getSession().addEventListener(event ->
        {
            if (event.getKind() == LiveEvent.Kind.CALLS)
            {
                log.add(event.getCalls());
                SwingUtilities.invokeLater(refresh::changed);
            }
        });
        updateStatus();
    }

    private ThemedJPanel createControls()
    {
        ThemedJPanel controls = new ThemedJPanel(BackgroundStyle.PRIMARY, new WrapLayout(FlowLayout.LEFT, 6, 4));
        JButton clear = new JButton("Clear");
        stop.addActionListener(e -> actions.stopAll());
        clear.addActionListener(e -> clear());
        hold.addActionListener(e -> refresh.changed());
        hold.setToolTipText("Keep the list as it is; calls are still recorded");
        mostInSecond.addChangeListener(e -> actions.setMostInSecond((Integer) mostInSecond.getValue()));
        mostInSecond.setToolTipText("Calls beyond this number are only counted, so that the program is not held up");
        Typing.onTyped(filterField, this::applyFilter);
        controls.add(stop);
        controls.add(clear);
        controls.add(hold);
        controls.add(new JLabel("Filter:"));
        controls.add(filterField);
        controls.add(new JLabel("Calls per second and method:"));
        controls.add(mostInSecond);
        return controls;
    }

    private void styleMethod(JLabel cell, TracedCall call)
    {
        cell.setForeground(call.getEnd() == null ? JStudioTheme.getTextSecondary() : JStudioTheme.getTextPrimary());
    }

    private static boolean hasThrown(TracedCall call)
    {
        return call.getEnd() != null && !call.getEnd().getThrown().isEmpty();
    }

    private static long nanosOf(TracedCall call)
    {
        return call.getEnd() == null ? -1 : call.getEnd().getNanos();
    }

    private void applyFilter()
    {
        String wanted = filterField.getText().trim().toLowerCase(Locale.ROOT);
        table.setFilter(wanted.isEmpty() ? null : call -> text.contains(call, wanted));
    }

    private void clear()
    {
        log.clear();
        table.setResults(List.of());
        updateStatus();
    }

    private void show(List<TracedCall> calls)
    {
        if (!hold.isSelected())
        {
            table.setResults(calls);
            describe(table.getChosen().stream().findFirst().orElse(null));
        }
        updateStatus();
    }

    private void describe(TracedCall call)
    {
        String description = call == null ? "" : text.describe(call);
        if (!description.equals(details.getText()))
        {
            details.setText(description);
            details.setCaretPosition(0);
        }
    }

    /** Keeps the newest call in sight if the last one shown was. The table has not grown yet when this is called. */
    private void followEnd()
    {
        Rectangle seen = table.getVisibleRect();
        boolean isAtEnd = seen.y + seen.height >= table.getHeight() - table.getRowHeight();
        if (isAtEnd && table.getRowCount() > 0 && table.getRowSorter().getSortKeys().isEmpty())
        {
            table.scrollRectToVisible(table.getCellRect(table.getRowCount() - 1, 0, true));
        }
    }

    private void showMenu(MouseEvent e)
    {
        int row = table.rowAtPoint(e.getPoint());
        if (!e.isPopupTrigger() || row < 0)
        {
            return;
        }
        table.setRowSelectionInterval(row, row);
        TracedCall call = table.getChosen().get(0);
        MemberName inProject = text.memberOf(call);
        JPopupMenu menu = new JPopupMenu();
        addItem(menu, "Go to " + inProject.getName(), () -> opener.accept(Symbol.of(inProject)));
        if (!ended && live.getTracer().getMethods().contains(call.getMethod()))
        {
            addItem(menu, "Stop Tracing " + inProject.getName(), () -> actions.stop(List.of(call.getMethod())));
        }
        menu.show(table, e.getX(), e.getY());
    }

    private static void addItem(JPopupMenu menu, String name, Runnable action)
    {
        JMenuItem item = new JMenuItem(name);
        item.addActionListener(e -> action.run());
        menu.add(item);
    }

    /** Shows which methods are traced now. */
    public void updateStatus()
    {
        int traced = ended ? 0 : live.getTracer().getMethods().size();
        stop.setEnabled(traced > 0);
        status.setText(describeTraced(traced) + (log.getTotal() == 0 ? "" : String.format(" - %,d calls", log.getTotal())) + (log.getLeftOut() == 0 ? "" : String.format(" - %,d more left out", log.getLeftOut())));
    }

    private String describeTraced(int traced)
    {
        if (ended)
        {
            return "No longer attached";
        }
        return traced == 0 ? "Right-click a method or class to trace it" : traced == 1 ? "1 method traced" : traced + " methods traced";
    }

    /**
     * Tells that the JVM is no longer attached.
     *
     * @return whether there are calls left to look at
     */
    public boolean end()
    {
        ended = true;
        mostInSecond.setEnabled(false);
        updateStatus();
        return log.getTotal() > 0;
    }
}
