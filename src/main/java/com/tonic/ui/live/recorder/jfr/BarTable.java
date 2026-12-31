package com.tonic.ui.live.recorder.jfr;

import com.tonic.ui.core.component.ThemedJTable;

import javax.swing.table.AbstractTableModel;
import java.awt.Dimension;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/** A sortable table whose numbers have a bar behind them that compares them with the largest of their column. */
final class BarTable<T> extends ThemedJTable
{

    private static final int ROW_HEIGHT = 24;

    private final List<T> rows;

    BarTable(List<T> rows, List<BarColumn<T>> columns)
    {
        super(new Rows<>(rows, columns));
        this.rows = rows;
        setAutoCreateRowSorter(true);
        setShowGrid(false);
        setIntercellSpacing(new Dimension(0, 0));
        setRowHeight(ROW_HEIGHT);
        for (int i = 0; i < columns.size(); i++)
        {
            BarColumn<T> column = columns.get(i);
            double largest = column.format == null ? 0 : rows.stream().mapToDouble(row -> (Double) column.value.apply(row)).max().orElse(0);
            getColumnModel().getColumn(i).setCellRenderer(new BarTableCellRenderer(column.format, largest));
        }
    }

    void onOpened(Consumer<T> action)
    {
        addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                int row = rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && row >= 0)
                {
                    action.accept(rows.get(convertRowIndexToModel(row)));
                }
            }
        });
    }

    private static final class Rows<T> extends AbstractTableModel
    {
        private final List<T> rows;
        private final List<BarColumn<T>> columns;

        private Rows(List<T> rows, List<BarColumn<T>> columns)
        {
            this.rows = rows;
            this.columns = columns;
        }

        @Override
        public int getRowCount()
        {
            return rows.size();
        }

        @Override
        public int getColumnCount()
        {
            return columns.size();
        }

        @Override
        public String getColumnName(int column)
        {
            return columns.get(column).name;
        }

        @Override
        public Class<?> getColumnClass(int column)
        {
            return columns.get(column).format == null ? String.class : Double.class;
        }

        @Override
        public Object getValueAt(int row, int column)
        {
            return columns.get(column).value.apply(rows.get(row));
        }
    }
}
