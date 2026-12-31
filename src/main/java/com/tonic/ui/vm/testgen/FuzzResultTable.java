package com.tonic.ui.vm.testgen;

import com.tonic.service.vm.testgen.FuzzResult;
import com.tonic.ui.core.component.ThemedJTable;
import com.tonic.ui.theme.JStudioTheme;
import java.awt.Component;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

/** Lists the runs of a fuzzed method, each with a box that puts it into the test. */
final class FuzzResultTable extends ThemedJTable
{

    private static final String[] COLUMNS = {"Test", "Inputs", "Outcome", "Branches"};
    private static final int INCLUDED = 0;
    private static final int OUTCOME = 2;
    private static final int[] WIDTHS = {40, 260, 200, 220};

    private final Rows rows;

    /** The action is called whenever other runs are included. */
    FuzzResultTable(Runnable changed)
    {
        this(new Rows(changed));
    }

    private FuzzResultTable(Rows rows)
    {
        super(rows);
        this.rows = rows;
        for (int column = 0; column < WIDTHS.length; column++)
        {
            getColumnModel().getColumn(column).setPreferredWidth(WIDTHS[column]);
        }
        getColumnModel().getColumn(INCLUDED).setMaxWidth(WIDTHS[INCLUDED]);
        setDefaultRenderer(String.class, new Cell());
    }

    void setResults(List<FuzzResult> results)
    {
        rows.results = List.copyOf(results);
        includeOneOfEachKind();
    }

    void include(boolean included)
    {
        rows.include(result -> included);
    }

    void includeOneOfEachKind()
    {
        Set<String> seen = new HashSet<>();
        rows.include(result -> seen.add(result.getOutcomeKey()));
    }

    List<FuzzResult> getIncluded()
    {
        return rows.results.stream().filter(rows.included::contains).collect(Collectors.toList());
    }

    private final class Cell extends DefaultTableCellRenderer
    {
        private Cell()
        {
            putClientProperty("html.disable", Boolean.TRUE);
        }

        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            boolean succeeded = rows.results.get(row).getResult().isSuccess();
            setForeground(column != OUTCOME || isSelected ? JStudioTheme.getTextPrimary() : succeeded ? JStudioTheme.getSuccess() : JStudioTheme.getError());
            setToolTipText(String.valueOf(value));
            return this;
        }
    }

    private static final class Rows extends AbstractTableModel
    {

        private final Runnable changed;
        private final Set<FuzzResult> included = new HashSet<>();
        private List<FuzzResult> results = new ArrayList<>();

        private Rows(Runnable changed)
        {
            this.changed = changed;
        }

        private void include(Predicate<FuzzResult> wanted)
        {
            included.clear();
            results.stream().filter(wanted).forEach(included::add);
            fireTableDataChanged();
            changed.run();
        }

        @Override
        public int getRowCount()
        {
            return results.size();
        }

        @Override
        public int getColumnCount()
        {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column)
        {
            return COLUMNS[column];
        }

        @Override
        public Class<?> getColumnClass(int column)
        {
            return column == INCLUDED ? Boolean.class : String.class;
        }

        @Override
        public boolean isCellEditable(int row, int column)
        {
            return column == INCLUDED;
        }

        @Override
        public Object getValueAt(int row, int column)
        {
            FuzzResult result = results.get(row);
            switch (column)
            {
                case INCLUDED:
                    return included.contains(result);
                case OUTCOME:
                    return result.describeOutcome();
                case 1:
                    return result.describeInputs();
                default:
                    return result.getBranchSummary();
            }
        }

        @Override
        public void setValueAt(Object value, int row, int column)
        {
            if (Boolean.TRUE.equals(value))
            {
                included.add(results.get(row));
            }
            else
            {
                included.remove(results.get(row));
            }
            changed.run();
        }
    }
}
