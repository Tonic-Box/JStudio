package com.tonic.ui.analysis;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.Load;
import com.tonic.ui.core.component.LoadingOverlay;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTextArea;
import com.tonic.ui.core.constants.ColumnWidths;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.editor.bytecode.BytecodeFormatter;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.similarity.MethodSignature;
import com.tonic.yabr.analysis.similarity.MethodSimilarityAnalyzer;
import com.tonic.yabr.analysis.similarity.SimilarityMetric;
import com.tonic.yabr.analysis.similarity.SimilarityResult;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The method-similarity tab: lists pairs of similar, duplicate or renamed methods and shows a pair side by side. */
public class SimilarityPanel extends ThemedJPanel
{

    private static final int LIMIT = 100_000;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 10_000;
    private static final int DUPLICATE_SCORE = 95;
    private static final int SIMILAR_SCORE = 80;

    private final ProjectModel project;
    private final JComboBox<SimilarityMetric> metricBox = new JComboBox<>(SimilarityMetric.values());
    private final JSlider scoreSlider = new JSlider(50, 100, SIMILAR_SCORE);
    private final JSpinner sizeSpinner = new JSpinner(new SpinnerNumberModel(DEFAULT_SIZE, 1, MAX_SIZE, 1));
    private final ResultsTable<SimilarityResult> table = new ResultsTable<>(List.of(
            ResultsColumn.number("Score", 60, SimilarityResult::getScorePercent, SimilarityPanel::styleScore),
            ResultsColumn.text("Method 1", ColumnWidths.CLASS_NAME, result -> result.getMethod1().getDisplayName()),
            ResultsColumn.text("Method 2", ColumnWidths.CLASS_NAME, result -> result.getMethod2().getDisplayName()),
            ResultsColumn.text("Metric", 100, result -> result.getPrimaryMetric().getDisplayName())));
    private final LoadingOverlay overlay = new LoadingOverlay();
    private final LatestLoad comparison = new LatestLoad();
    private final MethodView first = new MethodView();
    private final MethodView second = new MethodView();
    private final ThemedJTextArea detailsArea = new ThemedJTextArea(4, 40);
    private final JLabel statusLabel = new JLabel("Choose what to look for. The first search of a project reads all its methods.");

    /** Held while the index is built or searched, as one search is told to stop before the next begins. */
    private final Object indexLock = new Object();
    private MethodSimilarityAnalyzer index;
    private long indexVersion;
    private int indexSize;

    /**
     * Builds the controls, results table, comparison view and status line.
     *
     * @param project the project whose methods are compared
     */
    public SimilarityPanel(ProjectModel project)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.project = project;

        table.onSelected(this::compare);
        table.onOpened(result -> MethodLink.open(this, project, result.getMethod1().getClassName(), result.getMethod1().getMethodName(), result.getMethod1().getDescriptor()));
        detailsArea.setEditable(false);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM));

        JPanel results = new JPanel(new BorderLayout());
        results.setOpaque(false);
        results.add(overlay.over(new ThemedJScrollPane(table)), BorderLayout.CENTER);
        results.add(statusLabel, BorderLayout.SOUTH);
        JPanel methods = new JPanel(new GridLayout(1, 2, UIConstants.SPACING_SMALL, 0));
        methods.setOpaque(false);
        methods.add(first);
        methods.add(second);
        JPanel compared = new JPanel(new BorderLayout());
        compared.setOpaque(false);
        compared.add(methods, BorderLayout.CENTER);
        compared.add(new ThemedJScrollPane(detailsArea), BorderLayout.SOUTH);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, results, compared);
        split.setDividerLocation(220);
        split.setResizeWeight(0.4);
        add(createToolbar(), BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    private JPanel createToolbar()
    {
        metricBox.setSelectedItem(SimilarityMetric.COMBINED);
        metricBox.setRenderer(new DefaultListCellRenderer()
        {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int row, boolean isSelected, boolean cellHasFocus)
            {
                return super.getListCellRendererComponent(list, ((SimilarityMetric) value).getDisplayName(), row, isSelected, cellHasFocus);
            }
        });
        JLabel scoreLabel = new JLabel(scoreSlider.getValue() + "%");
        scoreSlider.setOpaque(false);
        scoreSlider.setPreferredSize(new Dimension(100, 20));
        scoreSlider.addChangeListener(e -> scoreLabel.setText(scoreSlider.getValue() + "%"));
        sizeSpinner.setToolTipText("Shorter methods, such as getters, are left out");

        JPanel settings = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        settings.setOpaque(false);
        settings.add(new JLabel("Min instructions:"));
        settings.add(sizeSpinner);
        settings.add(new JLabel("Metric:"));
        settings.add(metricBox);
        settings.add(new JLabel("Min score:"));
        settings.add(scoreSlider);
        settings.add(scoreLabel);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        actions.setOpaque(false);
        actions.add(button("Find Similar", "Pairs that reach the score by the chosen metric", this::findSimilar));
        actions.add(button("Find Duplicates", "Pairs that are at least 95% alike by all metrics together", () -> find("Looking for duplicates...", "duplicate pairs", MethodSimilarityAnalyzer::findDuplicates)));
        actions.add(button("Find Renamed", "Pairs with other names whose opcodes are at least 90% alike", () -> find("Looking for renamed copies...", "pairs that may be renamed copies", MethodSimilarityAnalyzer::findRenamedCopies)));
        actions.add(button("Export CSV", "Write the pairs to a file", this::exportResults));

        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.setOpaque(false);
        toolbar.add(settings, BorderLayout.NORTH);
        toolbar.add(actions, BorderLayout.SOUTH);
        return toolbar;
    }

    private static JButton button(String text, String toolTip, Runnable action)
    {
        JButton button = new JButton(text);
        button.setToolTipText(toolTip);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void findSimilar()
    {
        SimilarityMetric metric = (SimilarityMetric) metricBox.getSelectedItem();
        double score = scoreSlider.getValue() / 100.0;
        find("Looking for similar methods...", "similar pairs", methods -> methods.findAllSimilar(metric, score));
    }

    private void find(String message, String what, Function<MethodSimilarityAnalyzer, List<SimilarityResult>> search)
    {
        int size = (Integer) sizeSpinner.getValue();
        table.setResults(List.of());
        statusLabel.setText(message);
        overlay.load(message, load -> find(load, size, search), found ->
        {
            table.setResults(found);
            statusLabel.setText(found.size() < LIMIT ? String.format("Found %,d %s.", found.size(), what) : String.format("Stopped at %,d %s. Raise the minimum to see others.", found.size(), what));
        });
    }

    private List<SimilarityResult> find(Load load, int size, Function<MethodSimilarityAnalyzer, List<SimilarityResult>> search)
    {
        synchronized (indexLock)
        {
            long version = project.getBytecodeVersion();
            if (index == null || indexVersion != version || indexSize != size)
            {
                index = null;
                MethodSimilarityAnalyzer methods = new MethodSimilarityAnalyzer(project.getClassPool());
                methods.setMinInstructions(size);
                methods.setMaxResults(LIMIT);
                methods.setProgressCallback(load::report);
                methods.buildIndex();
                index = methods;
                indexVersion = version;
                indexSize = size;
            }
            index.setProgressCallback(load::report);
            return search.apply(index);
        }
    }

    private void compare(SimilarityResult result)
    {
        if (result == null)
        {
            comparison.cancel();
            first.clear();
            second.clear();
            detailsArea.setText("");
            return;
        }
        comparison.run(load -> List.of(bytecodeOf(result.getMethod1()), bytecodeOf(result.getMethod2())), texts ->
        {
            first.show(result.getMethod1(), texts.get(0));
            second.show(result.getMethod2(), texts.get(1));
            detailsArea.setText(describe(result));
            detailsArea.setCaretPosition(0);
        });
    }

    private String bytecodeOf(MethodSignature signature)
    {
        ClassEntryModel owner = project.getClass(signature.getClassName());
        MethodEntryModel method = owner == null ? null : owner.getMethod(signature.getMethodName(), signature.getDescriptor());
        return method == null ? "// The method is not in the project any more" : new BytecodeFormatter(method.getMethodEntry()).format();
    }

    private static String describe(SimilarityResult result)
    {
        String scores = Arrays.stream(SimilarityMetric.values()).filter(metric -> metric != SimilarityMetric.COMBINED).map(metric -> String.format("%s: %.0f%%", metric.getDisplayName(), result.getScore(metric) * 100)).collect(Collectors.joining("  "));
        return "Overall Score: " + result.getScorePercent() + "% (" + result.getSummary() + ")\nIndividual Scores: " + scores + "\nMethod 1: " + describe(result.getMethod1()) + "\nMethod 2: " + describe(result.getMethod2());
    }

    private static String describe(MethodSignature method)
    {
        return method.getInstructionCount() + " instructions, " + method.getBranchCount() + " branches, " + method.getCallCount() + " calls";
    }

    private void exportResults()
    {
        List<SimilarityResult> results = List.copyOf(table.getResults());
        if (results.isEmpty())
        {
            statusLabel.setText("There are no pairs to export.");
            return;
        }
        FileExports.saveText(this, "Export Similarity Results", "similarity_results.csv", "CSV files", List.of("csv"), file -> toCsv(results), file -> statusLabel.setText(String.format("Exported %,d pairs to %s.", results.size(), file.getName())));
    }

    private static String toCsv(List<SimilarityResult> results)
    {
        StringBuilder csv = new StringBuilder("Score,Method1,Method2,Metric,ExactBytecode,OpcodeSequence,Structural\n");
        for (SimilarityResult result : results)
        {
            csv.append(String.format(Locale.ROOT, "%d,%s,%s,%s,%.2f,%.2f,%.2f%n", result.getScorePercent(), result.getMethod1().getFullReference(), result.getMethod2().getFullReference(), result.getPrimaryMetric().getDisplayName(), result.getScore(SimilarityMetric.EXACT_BYTECODE), result.getScore(SimilarityMetric.OPCODE_SEQUENCE), result.getScore(SimilarityMetric.STRUCTURAL)));
        }
        return csv.toString();
    }

    private static void styleScore(JLabel cell, SimilarityResult result)
    {
        cell.setHorizontalAlignment(SwingConstants.CENTER);
        if (result.getScorePercent() >= SIMILAR_SCORE)
        {
            Color color = result.getScorePercent() >= DUPLICATE_SCORE ? JStudioTheme.getSuccess() : JStudioTheme.getWarning();
            cell.setBackground(new Color(color.getRed() / 5, color.getGreen() / 3, color.getBlue() / 5));
        }
    }

    /** One method of a pair. */
    private static final class MethodView extends JPanel
    {
        private final JLabel name = new JLabel(" ");
        private final ThemedJTextArea code = new ThemedJTextArea();

        private MethodView()
        {
            super(new BorderLayout());
            setOpaque(false);
            name.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL));
            code.setEditable(false);
            add(name, BorderLayout.NORTH);
            add(new ThemedJScrollPane(code), BorderLayout.CENTER);
        }

        private void show(MethodSignature method, String text)
        {
            name.setText(method.getDisplayName() + method.getDescriptor());
            code.setText(text);
            code.setCaretPosition(0);
        }

        private void clear()
        {
            name.setText(" ");
            code.setText("");
        }
    }
}
