package com.tonic.ui.vm.heap;

import com.tonic.service.vm.heap.HeapRecorder;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.Showing;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.service.vm.IsolatedRun;
import com.tonic.ui.vm.MethodSelectorPanel;
import com.tonic.ui.vm.RunBar;
import com.tonic.ui.vm.arguments.ArgumentsPanel;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.live.value.ValueParseException;
import com.tonic.service.vm.heap.model.HeapObject;
import com.tonic.service.vm.heap.model.HeapSnapshot;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MethodEntry;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.SpinnerNumberModel;

/** Runs a method and shows the objects it allocated: how many of each class, where, what they hold and what was written to them. */
public class HeapForensicsPanel extends ThemedJPanel
{

    private static final String NO_METHOD = "Double-click a method to select it";
    private static final int MOST_FRAMES = 10;
    private static final int ID_WIDTH = 90;
    private static final int LOCATION_WIDTH = 260;
    private static final int LEFT_WIDTH = 380;
    private static final int SELECTOR_HEIGHT = 400;
    private static final int CLASSES_WIDTH = 320;
    private static final int OBJECTS_HEIGHT = 280;

    private final ArgumentsPanel arguments = new ArgumentsPanel(false);
    private final ClassSummaryPanel classes = new ClassSummaryPanel();
    private final ResultsTable<HeapObject> objects = new ResultsTable<>(List.of(
            ResultsColumn.number("Id", ID_WIDTH, HeapObject::getId),
            ResultsColumn.number("Instruction", ID_WIDTH, object -> (int) Math.min(Integer.MAX_VALUE, object.getAllocationTime())),
            ResultsColumn.text("Allocated in", LOCATION_WIDTH, object -> object.getLocation() == null ? "Not recorded" : object.getLocation().getMethod())));
    private final ObjectDetailPanel details = new ObjectDetailPanel();
    private final RunBar runBar = new RunBar("Run Analysis", this::run);
    private final JCheckBox recordWrites = new JCheckBox("Record writes", true);
    private final JSpinner frames = new JSpinner(new SpinnerNumberModel(1, 0, MOST_FRAMES, 1));
    private final JButton snapshotButton = new JButton("Snapshot...");
    private final JLabel outcome = new JLabel();
    private final JLabel statistics = new JLabel();
    private ProjectModel project;
    private HeapRecorder recorder;
    private HeapSnapshot snapshot;

    /** Creates the panel with no method selected. */
    public HeapForensicsPanel()
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        MethodSelectorPanel selector = new MethodSelectorPanel("Method Browser");
        selector.setOnMethodSelected(this::select);
        classes.onSelected(name -> objects.setResults(name == null || recorder == null ? List.of() : recorder.getObjects(name)));
        objects.onSelected(details::setObject);
        objects.onArranged(() ->
        {
            if (objects.getSelectedRow() < 0 && objects.getRowCount() > 0)
            {
                objects.setRowSelectionInterval(0, 0);
            }
        });

        JSplitPane left = new JSplitPane(JSplitPane.VERTICAL_SPLIT, selector, arguments);
        left.setDividerLocation(SELECTOR_HEIGHT);
        JSplitPane inspected = new JSplitPane(JSplitPane.VERTICAL_SPLIT, titled(new JScrollPane(objects), "Objects"), titled(details, "Object"));
        inspected.setDividerLocation(OBJECTS_HEIGHT);
        JSplitPane right = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled(classes, "Classes"), inspected);
        right.setDividerLocation(CLASSES_WIDTH);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setDividerLocation(LEFT_WIDTH);

        JPanel status = new ThemedJPanel(BackgroundStyle.PRIMARY, new GridLayout(2, 1));
        status.add(outcome);
        status.add(statistics);
        addOptions();
        add(runBar, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        clear();
        outcome.setText(NO_METHOD);
        Showing.onShown(this, this::followProject);
        Showing.listenWhileShown(this, ProjectLoadedEvent.class, event -> followProject());
    }

    private void addOptions()
    {
        recordWrites.setOpaque(false);
        recordWrites.setToolTipText("Record every write to a field or an array element of the objects");
        frames.setToolTipText("How many of the running methods are recorded for each allocation and write");
        snapshotButton.setToolTipText("Keep the number of objects of each class to compare the next runs with");
        snapshotButton.addActionListener(e -> takeSnapshot());
        JButton clearButton = new JButton("Clear");
        clearButton.addActionListener(e -> clear());
        runBar.add(recordWrites);
        runBar.add(new JLabel("Callers:"));
        runBar.add(frames);
        runBar.add(snapshotButton);
        runBar.add(clearButton);
    }

    private static JComponent titled(JComponent component, String title)
    {
        JPanel panel = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        panel.setBorder(BorderFactory.createTitledBorder(title));
        panel.add(component, BorderLayout.CENTER);
        panel.setMinimumSize(new Dimension(0, 0));
        return panel;
    }

    private void followProject()
    {
        ProjectModel current = ProjectService.getInstance().getCurrentProject();
        if (project != current)
        {
            project = current;
            runBar.stop();
            arguments.setMethod(null);
            runBar.setReady(false);
            clear();
            outcome.setText(NO_METHOD);
        }
    }

    private void select(MethodEntryModel selected)
    {
        MethodEntry method = selected.getMethodEntry();
        arguments.setMethod(method);
        runBar.setReady(true);
        outcome.setText("Selected " + method.getOwnerName() + "." + method.getName() + method.getDesc());
    }

    private void run()
    {
        CallArguments call;
        try
        {
            call = arguments.read();
        }
        catch (ValueParseException e)
        {
            outcome.setText(e.getMessage());
            return;
        }

        show(null);
        runBar.saveLimits();
        ProjectModel target = project;
        HeapRecorder recording = new HeapRecorder(recordWrites.isSelected(), (Integer) frames.getValue());
        IsolatedRun run = new IsolatedRun(call, false);
        snapshotButton.setEnabled(false);
        outcome.setText("Running " + call.getMethod().getName());
        runBar.run(() -> run.execute(recording), run::stop, result ->
        {
            if (target == project)
            {
                showResult(call, result, recording);
            }
        }, failure -> outcome.setText("Failed: " + Failures.describe(failure)));
    }

    private void showResult(CallArguments call, ExecutionResult result, HeapRecorder recording)
    {
        outcome.setText(call.getMethod().getName() + (result.isSuccess() ? " returned " : " failed: ") + result.getSummary() + "  (" + result.getFormattedStatistics() + ")");
        show(recording.getMachine() == null ? null : recording);
    }

    private void show(HeapRecorder shown)
    {
        recorder = shown;
        snapshotButton.setEnabled(shown != null);
        details.setMachine(shown == null ? null : shown.getMachine());
        classes.update(shown == null ? Map.of() : shown.getClassCounts(), snapshot);
        showStatistics();
    }

    private void showStatistics()
    {
        String recorded = recorder == null ? "Nothing recorded" : recorder.getObjectCount() + " objects, " + recorder.getWriteCount() + " writes" + (recorder.isCut() ? ", the rest was too much to record" : "");
        statistics.setText(recorded + (snapshot == null ? "" : ". Compared with " + snapshot.getLabel() + " (" + snapshot.getObjectCount() + " objects)"));
    }

    private void takeSnapshot()
    {
        String label = JOptionPane.showInputDialog(this, "Snapshot name:", "Snapshot");
        if (label != null && !label.isBlank())
        {
            snapshot = new HeapSnapshot(label.trim(), recorder.getClassCounts());
            show(recorder);
        }
    }

    private void clear()
    {
        snapshot = null;
        show(null);
    }
}
