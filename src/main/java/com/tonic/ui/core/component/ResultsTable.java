package com.tonic.ui.core.component;

import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.VisibleText;

import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Component;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** A table with one result to a row. It is filtered and sorted off the event thread, so that a long list does not hold up the window. */
public final class ResultsTable<T> extends ThemedJTable
{

    private static final int NARROWEST_CHARACTER = 4;

    private final Rows<T> rows;
    private final CoalescedLoad arrangement = new CoalescedLoad(this::arrange, this::show);
    private final List<T> all = new ArrayList<>();
    private Predicate<T> filter;
    private RowSorter.SortKey sortKey;
    private T selected;
    private boolean showing;
    private Consumer<T> opened = result ->
    {
    };
    private Consumer<T> selectionChanged = result ->
    {
    };
    private Runnable arranged = () ->
    {
    };

    /**
     * Creates an empty table.
     *
     * @param columns its columns, from left to right
     */
    public ResultsTable(List<ResultsColumn<T>> columns)
    {
        this(new Rows<>(columns));
    }

    private ResultsTable(Rows<T> rows)
    {
        super(rows);
        this.rows = rows;
        for (int i = 0; i < rows.columns.size(); i++)
        {
            getColumnModel().getColumn(i).setPreferredWidth(rows.columns.get(i).getWidth());
        }
        setDefaultRenderer(Object.class, new Cell());
        setRowSorter(new HeaderOrder());
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        getSelectionModel().addListSelectionListener(e ->
        {
            if (!e.getValueIsAdjusting() && !showing)
            {
                select();
            }
        });
        addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                int row = rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && row >= 0)
                {
                    opened.accept(rows.shown.get(row));
                }
            }
        });
    }

    /**
     * Sets what a double click on a result does.
     *
     * @param action receives the result
     */
    public void onOpened(Consumer<T> action)
    {
        opened = action;
    }

    /**
     * Sets what happens when another result is selected.
     *
     * @param action receives the result, or null when none is selected any more
     */
    public void onSelected(Consumer<T> action)
    {
        selectionChanged = action;
    }

    /**
     * Sets what happens each time other results are shown.
     *
     * @param action is run on the event thread
     */
    public void onArranged(Runnable action)
    {
        arranged = action;
    }

    /**
     * Replaces the results.
     *
     * @param results the results, in the order they have when they are not sorted by a column
     */
    public void setResults(Collection<T> results)
    {
        all.clear();
        all.addAll(results);
        if (isArranged())
        {
            show(new ArrayList<>(all));
        }
    }

    /**
     * Adds results after the others.
     *
     * @param results the results
     */
    public void addResults(Collection<T> results)
    {
        all.addAll(results);
        if (!results.isEmpty() && isArranged())
        {
            int first = rows.shown.size();
            rows.shown.addAll(results);
            rows.fireTableRowsInserted(first, rows.shown.size() - 1);
            arranged.run();
        }
    }

    /**
     * Sets which results are shown.
     *
     * @param wanted accepts the results to show, off the event thread, or null to show them all
     */
    public void setFilter(Predicate<T> wanted)
    {
        filter = wanted;
        arrangement.changed();
    }

    /**
     * Returns every result, shown or not.
     *
     * @return a read-only view
     */
    public List<T> getResults()
    {
        return Collections.unmodifiableList(all);
    }

    /**
     * Returns the results that are selected.
     *
     * @return the results, from top to bottom
     */
    public List<T> getChosen()
    {
        return Arrays.stream(getSelectedRows()).mapToObj(rows.shown::get).collect(Collectors.toList());
    }

    /**
     * Selects a result and scrolls to it, unless it is filtered out.
     *
     * @param result the result
     */
    public void reveal(T result)
    {
        int row = rows.shown.indexOf(result);
        if (row >= 0)
        {
            setRowSelectionInterval(row, row);
            scrollRectToVisible(getCellRect(row, 0, true));
        }
    }

    /** Tells whether the results are shown as they come. If not, they are filtered and sorted first. */
    private boolean isArranged()
    {
        if (filter == null && sortKey == null && !arrangement.isPending())
        {
            return true;
        }
        arrangement.changed();
        return false;
    }

    private Callable<List<T>> arrange()
    {
        List<T> results = new ArrayList<>(all);
        Predicate<T> wanted = filter;
        RowSorter.SortKey key = sortKey;
        return () ->
        {
            List<T> kept = wanted == null ? results : results.stream().filter(wanted).collect(Collectors.toCollection(ArrayList::new));
            if (key != null)
            {
                ResultsColumn<T> column = rows.columns.get(key.getColumn());
                kept.sort(key.getSortOrder() == SortOrder.DESCENDING ? column.getOrder().reversed() : column.getOrder());
            }
            return kept;
        };
    }

    private void show(List<T> results)
    {
        showing = true;
        rows.shown = results;
        rows.fireTableDataChanged();
        int row = selected == null ? -1 : results.indexOf(selected);
        if (row >= 0)
        {
            setRowSelectionInterval(row, row);
        }
        showing = false;
        select();
        arranged.run();
    }

    private void select()
    {
        int row = getSelectedRow();
        T now = row < 0 ? null : rows.shown.get(row);
        if (now != selected)
        {
            selected = now;
            selectionChanged.accept(now);
        }
    }

    private static final class Rows<T> extends AbstractTableModel
    {
        private final List<ResultsColumn<T>> columns;
        private List<T> shown = new ArrayList<>();

        private Rows(List<ResultsColumn<T>> columns)
        {
            this.columns = List.copyOf(columns);
        }

        @Override
        public int getRowCount()
        {
            return shown.size();
        }

        @Override
        public int getColumnCount()
        {
            return columns.size();
        }

        @Override
        public String getColumnName(int column)
        {
            return columns.get(column).getName();
        }

        @Override
        public Object getValueAt(int row, int column)
        {
            return columns.get(column).getValue().apply(shown.get(row));
        }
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
            super.getTableCellRendererComponent(table, visiblePart(String.valueOf(value), table.getColumnModel().getColumn(column).getWidth()), isSelected, hasFocus, row, column);
            setHorizontalAlignment(SwingConstants.LEADING);
            setBackground(JStudioTheme.getBgSecondary());
            setForeground(JStudioTheme.getTextPrimary());
            rows.columns.get(convertColumnIndexToModel(column)).getStyle().accept(this, rows.shown.get(row));
            if (isSelected)
            {
                setBackground(table.getSelectionBackground());
                setForeground(table.getSelectionForeground());
            }
            return this;
        }
    }

    /** Leaves out what does not fit into a cell, which would be measured all the same, and keeps the rest on one line. */
    private static String visiblePart(String text, int width)
    {
        String start = text.substring(0, Math.min(text.length(), width / NARROWEST_CHARACTER + 1));
        return VisibleText.of(start).replace("\n", "\\n");
    }

    /** Tells the header which column the results are sorted by. The rows are in that order already, so none is moved. */
    private final class HeaderOrder extends RowSorter<Rows<T>>
    {
        @Override
        public Rows<T> getModel()
        {
            return rows;
        }

        @Override
        public void toggleSortOrder(int column)
        {
            boolean ascending = sortKey != null && sortKey.getColumn() == column && sortKey.getSortOrder() == SortOrder.ASCENDING;
            setSortKeys(List.of(new SortKey(column, ascending ? SortOrder.DESCENDING : SortOrder.ASCENDING)));
        }

        @Override
        public void setSortKeys(List<? extends SortKey> keys)
        {
            sortKey = keys == null || keys.isEmpty() ? null : keys.get(0);
            fireSortOrderChanged();
            arrangement.changed();
        }

        @Override
        public List<? extends SortKey> getSortKeys()
        {
            return sortKey == null ? List.of() : List.of(sortKey);
        }

        @Override
        public int convertRowIndexToModel(int index)
        {
            return index;
        }

        @Override
        public int convertRowIndexToView(int index)
        {
            return index;
        }

        @Override
        public int getViewRowCount()
        {
            return rows.getRowCount();
        }

        @Override
        public int getModelRowCount()
        {
            return rows.getRowCount();
        }

        @Override
        public void modelStructureChanged()
        {
        }

        @Override
        public void allRowsChanged()
        {
        }

        @Override
        public void rowsInserted(int firstRow, int endRow)
        {
        }

        @Override
        public void rowsDeleted(int firstRow, int endRow)
        {
        }

        @Override
        public void rowsUpdated(int firstRow, int endRow)
        {
        }

        @Override
        public void rowsUpdated(int firstRow, int endRow, int column)
        {
        }
    }
}
