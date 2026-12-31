package com.tonic.ui.analysis;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.simulation.SimulationService;
import com.tonic.simulation.export.FindingsExporter;
import com.tonic.simulation.model.SimulationFinding;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsSearch;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTextArea;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** The code-analysis tab: simulates a method, a class or the whole project and lists the findings with a filter and details. */
public class SimulationPanel extends ThemedJPanel
{

    private static final int LIMIT = 100_000;
    private static final String ALL = "All";
    private static final Comparator<SimulationFinding> BY_PLACE = Comparator.comparing(SimulationFinding::getClassName).thenComparing(SimulationFinding::getMethodName).thenComparing(SimulationFinding::getMethodDesc).thenComparing(SimulationFinding::getBlockId);

    private final ProjectModel project;
    private final EditorSelection editorSelection;
    private final ResultsTable<SimulationFinding> table = new ResultsTable<>(List.of(
            ResultsColumn.text("Type", 100, finding -> finding.getType().name()),
            ResultsColumn.text("Severity", 80, finding -> finding.getSeverity().name(), (cell, finding) -> cell.setForeground(colorOf(finding.getSeverity()))),
            ResultsColumn.text("Class", 200, finding -> finding.getClassName().substring(finding.getClassName().lastIndexOf('/') + 1)),
            ResultsColumn.text("Method", 150, SimulationFinding::getMethodName),
            ResultsColumn.text("Block", 60, finding -> finding.getBlockId() < 0 ? "-" : "B" + finding.getBlockId())));
    private final ResultsSearch<SimulationFinding> search = new ResultsSearch<>(table, LIMIT, "methods", "findings", "Open a class or a method and click Analyze Current, or click Analyze Project.");
    private final ThemedJTextArea detailsArea = new ThemedJTextArea();
    private final JComboBox<String> filterBox = new JComboBox<>();

    /**
     * Builds the toolbar, findings table, details and status line.
     *
     * @param project the project to analyze
     * @param editorSelection supplies the method, else the class, open in the editor for Analyze Current
     */
    public SimulationPanel(ProjectModel project, EditorSelection editorSelection)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.project = project;
        this.editorSelection = editorSelection;

        detailsArea.setEditable(false);
        detailsArea.setLineWrap(true);
        detailsArea.setWrapStyleWord(true);
        table.onSelected(this::showDetails);
        table.onOpened(finding -> MethodLink.open(this, project, finding.getClassName(), finding.getMethodName(), finding.getMethodDesc()));

        JPanel findings = new JPanel(new BorderLayout());
        findings.setOpaque(false);
        findings.add(new ThemedJScrollPane(table), BorderLayout.CENTER);
        findings.add(search, BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, findings, new ThemedJScrollPane(detailsArea));
        split.setDividerLocation(280);
        split.setResizeWeight(0.6);
        add(createToolbar(), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    private JPanel createToolbar()
    {
        filterBox.addItem(ALL);
        Arrays.stream(SimulationFinding.FindingType.values()).map(SimulationFinding.FindingType::getDisplayName).forEach(filterBox::addItem);
        filterBox.addActionListener(e -> applyFilter());

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        toolbar.setOpaque(false);
        toolbar.add(button("Analyze Current", "Simulate the method or class that is open in the editor", this::analyzeCurrentSelection));
        toolbar.add(button("Analyze Project", "Simulate all methods of the project", () -> analyze(project.getUserClasses().stream().map(ClassEntryModel::getMethods).collect(Collectors.toList()))));
        toolbar.add(new JLabel("Filter:"));
        toolbar.add(filterBox);
        toolbar.add(button("Export", "Export the findings to a JSON or HTML file", this::exportFindings));
        return toolbar;
    }

    private static JButton button(String text, String toolTip, Runnable action)
    {
        JButton button = new JButton(text);
        button.setToolTipText(toolTip);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void analyzeCurrentSelection()
    {
        MethodEntryModel method = editorSelection.currentMethod();
        ClassEntryModel owner = editorSelection.currentClass();
        if (method != null)
        {
            analyzeMethod(method);
        }
        else if (owner != null)
        {
            analyzeClass(owner);
        }
        else
        {
            search.tell("Open a class or a method in the editor first.");
        }
    }

    /** Reads what the editor has open. */
    public interface EditorSelection
    {
        /**
         * Reads the method the editor's caret is in.
         *
         * @return the method, or null
         */
        MethodEntryModel currentMethod();

        /**
         * Reads the class open in the front editor tab.
         *
         * @return the class, or null
         */
        ClassEntryModel currentClass();
    }

    /**
     * Analyzes one method in the background and lists its findings.
     *
     * @param method the method
     */
    public void analyzeMethod(MethodEntryModel method)
    {
        analyze(List.of(List.of(method)));
    }

    /**
     * Analyzes every method of a class in the background and lists the findings.
     *
     * @param classEntry the class
     */
    public void analyzeClass(ClassEntryModel classEntry)
    {
        analyze(List.of(classEntry.getMethods()));
    }

    private void analyze(List<List<MethodEntryModel>> methods)
    {
        search.start(methods.stream().mapToInt(List::size).sum(), BY_PLACE, run -> run.forEachIn(methods, method -> SimulationService.analyze(project, method).forEach(run::add)));
    }

    private void applyFilter()
    {
        String wanted = (String) filterBox.getSelectedItem();
        table.setFilter(ALL.equals(wanted) ? null : finding -> finding.getType().getDisplayName().equals(wanted));
    }

    private void exportFindings()
    {
        List<SimulationFinding> findings = List.copyOf(table.getResults());
        if (findings.isEmpty())
        {
            search.tell("There are no findings to export.");
            return;
        }
        FileExports.saveText(this, "Export Findings", "findings.json", "JSON or HTML files", List.of("json", "html"), file -> file.getName().endsWith(".html") ? FindingsExporter.toHtml(findings) : FindingsExporter.toJson(findings), file -> search.tell(String.format("Exported %,d findings to %s.", findings.size(), file.getName())));
    }

    private void showDetails(SimulationFinding finding)
    {
        detailsArea.setText(finding == null ? "" : "=== " + finding.getTitle() + " ===\n\nType: " + finding.getType() + "\nSeverity: " + finding.getSeverity() + "\nLocation: " + finding.getMethodSignature() + "\n\n--- Description ---\n" + finding.getDescription() + "\n\n--- Recommendation ---\n" + finding.getRecommendation());
        detailsArea.setCaretPosition(0);
    }

    private static Color colorOf(SimulationFinding.Severity severity)
    {
        switch (severity)
        {
            case CRITICAL:
            case HIGH:
                return JStudioTheme.getError();
            case MEDIUM:
                return JStudioTheme.getWarning();
            case LOW:
                return JStudioTheme.getInfo();
            default:
                return JStudioTheme.getTextSecondary();
        }
    }
}
