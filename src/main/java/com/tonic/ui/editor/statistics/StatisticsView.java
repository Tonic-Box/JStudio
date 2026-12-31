package com.tonic.ui.editor.statistics;

import com.tonic.ui.editor.statistics.charts.BarChart;
import com.tonic.ui.editor.statistics.charts.PieChart;
import com.tonic.ui.editor.statistics.charts.StatCard;
import com.tonic.model.ClassEntryModel;
import com.tonic.simulation.metrics.ComplexityMetrics;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.editor.view.AbstractEditorView;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/** The statistics view of a class: summary cards, charts of method size, complexity and opcode use, and a per-method table. */
public class StatisticsView extends AbstractEditorView
{

    private final ClassEntryModel classEntry;
    private final JPanel contentPanel;
    private final JScrollPane scrollPane;

    private StatCard methodCountCard;
    private StatCard fieldCountCard;
    private StatCard bytecodeCard;
    private StatCard complexityCard;

    private BarChart methodSizeChart;
    private PieChart complexityPieChart;
    private BarChart opcodeChart;
    private final ResultsTable<MethodStatistics> methodTable = new ResultsTable<>(List.of(
            ResultsColumn.text("Method", 180, method -> method.getMethod().getName()),
            number("Size", MethodStatistics::getSize),
            number("Stack", method -> method.getCode() == null ? 0 : method.getCode().getMaxStack()),
            number("Locals", method -> method.getCode() == null ? 0 : method.getCode().getMaxLocals()),
            measured("CCN", ComplexityMetrics::getCyclomaticComplexity),
            measured("Loops", ComplexityMetrics::getLoopCount),
            measured("Branches", ComplexityMetrics::getBranchCount)));

    /**
     * Creates the view; the figures fill on refresh.
     *
     * @param classEntry the class to show
     */
    public StatisticsView(ClassEntryModel classEntry)
    {
        this.classEntry = classEntry;

        contentPanel = new JPanel();
        contentPanel.setLayout(new BoxLayout(contentPanel, BoxLayout.Y_AXIS));
        contentPanel.setBackground(JStudioTheme.getBgTertiary());
        contentPanel.setBorder(new EmptyBorder(16, 16, 16, 16));

        buildUI();

        scrollPane = new JScrollPane(contentPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        scrollPane.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);
    }

    private void buildUI()
    {
        JPanel overviewPanel = createOverviewPanel();
        overviewPanel.setAlignmentX(LEFT_ALIGNMENT);
        contentPanel.add(overviewPanel);
        contentPanel.add(Box.createVerticalStrut(16));

        JPanel chartsRow = new JPanel(new GridLayout(1, 2, 16, 0));
        chartsRow.setOpaque(false);
        chartsRow.setAlignmentX(LEFT_ALIGNMENT);
        chartsRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 220));

        methodSizeChart = new BarChart("Method Sizes (bytes)");
        JScrollPane methodSizeScrollPane = createChartScrollPane(methodSizeChart);
        chartsRow.add(methodSizeScrollPane);

        complexityPieChart = new PieChart("Complexity Distribution");
        chartsRow.add(complexityPieChart);

        contentPanel.add(chartsRow);
        contentPanel.add(Box.createVerticalStrut(16));

        opcodeChart = new BarChart("Opcode Distribution");
        opcodeChart.setPercentageMode(true);
        JScrollPane opcodeScrollPane = createChartScrollPane(opcodeChart);
        opcodeScrollPane.setAlignmentX(LEFT_ALIGNMENT);
        opcodeScrollPane.setMaximumSize(new Dimension(Integer.MAX_VALUE, 280));
        opcodeScrollPane.setPreferredSize(new Dimension(500, 280));
        contentPanel.add(opcodeScrollPane);
        contentPanel.add(Box.createVerticalStrut(16));

        JScrollPane methodRows = new JScrollPane(methodTable);
        methodRows.setAlignmentX(LEFT_ALIGNMENT);
        methodRows.setPreferredSize(new Dimension(500, 230));
        methodRows.setMaximumSize(new Dimension(Integer.MAX_VALUE, 300));
        contentPanel.add(methodRows);

        contentPanel.add(Box.createVerticalGlue());
    }

    private JScrollPane createChartScrollPane(JPanel chart)
    {
        JScrollPane sp = new JScrollPane(chart);
        sp.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        sp.getVerticalScrollBar().setUnitIncrement(16);
        sp.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        return sp;
    }

    private JPanel createOverviewPanel()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new FlowLayout(FlowLayout.LEFT, 12, 0));
        panel.setOpaque(false);
        panel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 100));

        methodCountCard = new StatCard("0", "Methods", JStudioTheme.getAccent());
        fieldCountCard = new StatCard("0", "Fields", JStudioTheme.getInfo());
        bytecodeCard = new StatCard("0", "Bytes", JStudioTheme.getWarning());
        complexityCard = new StatCard("0.0", "Avg CCN", JStudioTheme.getSuccess());

        panel.add(methodCountCard);
        panel.add(fieldCountCard);
        panel.add(bytecodeCard);
        panel.add(complexityCard);

        return panel;
    }

    @Override
    protected void startLoading()
    {
        load("Calculating statistics...", load -> new ClassStatistics(classEntry), this::updateUI);
    }

    private void updateUI(ClassStatistics stats)
    {
        methodCountCard.setValue(String.valueOf(stats.getMethods().size()));
        fieldCountCard.setValue(String.valueOf(stats.getFieldCount()));
        bytecodeCard.setValue(formatBytes(stats.getSize()));
        complexityCard.setValue(String.format("%.1f", stats.getAverageComplexity()));

        List<BarChart.BarEntry> sizeEntries = new ArrayList<>();
        for (MethodStatistics method : stats.getMethods())
        {
            if (method.getCode() != null)
            {
                sizeEntries.add(new BarChart.BarEntry(method.getMethod().getName(), method.getSize()));
            }
        }
        methodSizeChart.setData(sizeEntries);

        List<PieChart.PieSlice> complexitySlices = new ArrayList<>();
        addSlice(complexitySlices, "Low (1-5)", stats.countComplexity(1, 5), JStudioTheme.getSuccess());
        addSlice(complexitySlices, "Medium (6-10)", stats.countComplexity(6, 10), JStudioTheme.getWarning());
        addSlice(complexitySlices, "High (11+)", stats.countComplexity(11, Integer.MAX_VALUE), JStudioTheme.getError());
        addSlice(complexitySlices, "Not measured", (int) stats.getMethods().stream().filter(MethodStatistics::isUnmeasured).count(), JStudioTheme.getTextSecondary());
        int totalMethods = complexitySlices.stream().mapToInt(slice -> (int) slice.getValue()).sum();
        complexityPieChart.setTitle("Complexity Distribution (" + totalMethods + (totalMethods == 1 ? " method)" : " methods)"));
        complexityPieChart.setData(complexitySlices);

        List<BarChart.BarEntry> opcodeEntries = new ArrayList<>();
        Color[] opcodeColors =
                {
                        JStudioTheme.getAccent(),
                        JStudioTheme.getInfo(),
                        JStudioTheme.getSuccess(),
                        JStudioTheme.getWarning(),
                        JStudioTheme.getError(),
                        JStudioTheme.getAccentSecondary(),
                        new Color(156, 136, 255),
                        new Color(255, 136, 136),
                        new Color(136, 255, 200),
                        new Color(200, 200, 200),
                        JStudioTheme.getTextSecondary()
                };

        Map<OpcodeCategory, Integer> distribution = stats.getOpcodes();
        int colorIndex = 0;
        for (OpcodeCategory category : OpcodeCategory.values())
        {
            int count = distribution.getOrDefault(category, 0);
            if (count > 0)
            {
                opcodeEntries.add(new BarChart.BarEntry(category.getDisplayName(), count, opcodeColors[colorIndex % opcodeColors.length]));
            }
            colorIndex++;
        }
        opcodeEntries.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
        opcodeChart.setData(opcodeEntries);

        methodTable.setResults(stats.getMethods());

        revalidate();
        repaint();
    }

    private static void addSlice(List<PieChart.PieSlice> slices, String label, int count, Color color)
    {
        if (count > 0)
        {
            slices.add(new PieChart.PieSlice(label, count, color));
        }
    }

    private static ResultsColumn<MethodStatistics> number(String name, ToIntFunction<MethodStatistics> number)
    {
        return ResultsColumn.number(name, 60, number, (cell, method) -> cell.setHorizontalAlignment(SwingConstants.TRAILING));
    }

    private static ResultsColumn<MethodStatistics> measured(String name, ToIntFunction<ComplexityMetrics> number)
    {
        return ResultsColumn.number(name, 60, method -> method.getComplexity() == null ? -1 : number.applyAsInt(method.getComplexity()), (cell, method) ->
        {
            cell.setHorizontalAlignment(SwingConstants.TRAILING);
            if (method.getComplexity() == null)
            {
                cell.setText(method.isUnmeasured() ? "?" : "");
            }
        });
    }

    private String formatBytes(int bytes)
    {
        if (bytes >= 1024 * 1024)
        {
            return String.format("%.1fMB", bytes / (1024.0 * 1024.0));
        }
        else if (bytes >= 1024)
        {
            return String.format("%.1fKB", bytes / 1024.0);
        }
        return String.valueOf(bytes);
    }
}
