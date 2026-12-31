package com.tonic.ui.vm.heap;

import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.service.vm.VMExecutionService;
import com.tonic.service.vm.heap.model.HeapObject;
import com.tonic.service.vm.heap.model.HeapSnapshot;
import java.awt.BorderLayout;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import lombok.AllArgsConstructor;

/** Lists how many objects of each class there are, the project's own classes first, and how that differs from a snapshot. */
public class ClassSummaryPanel extends ThemedJPanel
{

    private static final int NAME_WIDTH = 200;
    private static final int COUNT_WIDTH = 60;

    private final JTextField filterField = new JTextField();
    private final JLabel totals = new JLabel(" ");
    private final ResultsTable<ClassCount> table = new ResultsTable<>(List.of(
            ResultsColumn.text("Class", NAME_WIDTH, count -> HeapObject.simpleName(count.name), (cell, count) -> cell.setToolTipText(count.name)),
            ResultsColumn.number("Count", COUNT_WIDTH, count -> count.current),
            ResultsColumn.number("Change", COUNT_WIDTH, count -> count.current - count.before, ClassSummaryPanel::showChange)));

    /** Creates the panel with no counts. */
    public ClassSummaryPanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout(0, UIConstants.SPACING_SMALL));
        filterField.putClientProperty("JTextField.placeholderText", "Filter classes...");
        Typing.onTyped(filterField, this::applyFilter);
        table.onArranged(this::selectSomething);
        add(filterField, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(totals, BorderLayout.SOUTH);
    }

    private static void showChange(JLabel cell, ClassCount count)
    {
        int change = count.current - count.before;
        cell.setText(!count.compared ? "" : change > 0 ? "+" + change : String.valueOf(change));
        if (change != 0)
        {
            cell.setForeground(change > 0 ? JStudioTheme.getSuccess() : JStudioTheme.getError());
        }
    }

    private void applyFilter()
    {
        String wanted = filterField.getText().trim().toLowerCase(Locale.ROOT).replace('.', '/');
        table.setFilter(wanted.isEmpty() ? null : count -> count.name.toLowerCase(Locale.ROOT).contains(wanted));
    }

    private void selectSomething()
    {
        if (table.getSelectedRow() < 0 && table.getRowCount() > 0)
        {
            table.setRowSelectionInterval(0, 0);
        }
    }

    /**
     * Sets what happens when another class is selected.
     *
     * @param action receives the internal name of the class, or null when none is selected any more
     */
    void onSelected(Consumer<String> action)
    {
        table.onSelected(count -> action.accept(count == null ? null : count.name));
    }

    /**
     * Replaces the counts.
     *
     * @param counts the number of objects by internal class name
     * @param snapshot the counts to compare with, or null for none
     */
    void update(Map<String, Integer> counts, HeapSnapshot snapshot)
    {
        Map<String, Integer> before = snapshot == null ? Map.of() : snapshot.getClassCounts();
        Comparator<ClassCount> order = Comparator.comparing((ClassCount count) -> !count.own).thenComparing(count -> -count.current);
        table.setResults(counts.entrySet().stream().map(entry -> new ClassCount(entry.getKey(), entry.getValue(), before.getOrDefault(entry.getKey(), 0), snapshot != null, VMExecutionService.getInstance().isProjectClass(entry.getKey()))).sorted(order).collect(Collectors.toList()));
        totals.setText(counts.size() + " classes, " + counts.values().stream().mapToInt(Integer::intValue).sum() + " objects");
    }

    @AllArgsConstructor
    private static final class ClassCount
    {

        private final String name;
        private final int current;
        private final int before;
        private final boolean compared;
        private final boolean own;
    }
}
