package com.tonic.ui.live;

import com.tonic.event.EventBus;
import com.tonic.event.events.ScanSeedEvent;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.value.TypeNames;
import com.tonic.ui.core.component.ThemedJTable;
import com.tonic.ui.theme.JStudioTheme;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import javax.swing.DefaultCellEditor;
import javax.swing.JComboBox;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Point;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** A table of values read from the attached JVM, which can be edited, followed to the object they refer to, and looked for in the whole JVM. Values are written the way Java source writes them. */
public final class LiveFieldTable<T> extends ThemedJTable
{

    private static final int VALUE = 2;
    private static final String NULL = "null";

    private final Rows<T> model;

    /**
     * Creates an empty table.
     *
     * @param onEdited receives a row and the text typed over its value
     * @param onFollowed receives the row whose object is to be shown
     */
    public LiveFieldTable(BiConsumer<Row<T>, String> onEdited, Consumer<Row<T>> onFollowed)
    {
        super(new Rows<>(onEdited));
        this.model = rowsOf(getModel());
        setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        getColumnModel().getColumn(0).setPreferredWidth(180);
        getColumnModel().getColumn(1).setPreferredWidth(120);
        getColumnModel().getColumn(VALUE).setPreferredWidth(320);
        getColumnModel().getColumn(VALUE).setCellRenderer(new ValueRenderer());
        MouseAdapter mouse = new Mouse(onEdited, onFollowed);
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
    }

    @SuppressWarnings("unchecked")
    private static <T> Rows<T> rowsOf(Object model)
    {
        return (Rows<T>) model;
    }

    /**
     * Shows other rows.
     *
     * @param rows the rows
     */
    public void setRows(List<Row<T>> rows)
    {
        if (isEditing())
        {
            getCellEditor().cancelCellEditing();
        }
        model.rows = List.copyOf(rows);
        model.fireTableDataChanged();
    }

    @Override
    public TableCellEditor getCellEditor(int row, int column)
    {
        return "Z".equals(model.rows.get(convertRowIndexToModel(row)).type) ? new DefaultCellEditor(new JComboBox<>(new String[]{"true", "false"})) : new DefaultCellEditor(new JTextField());
    }

    private Row<T> valueAt(Point point)
    {
        int row = rowAtPoint(point);
        int column = columnAtPoint(point);
        return row >= 0 && column >= 0 && convertColumnIndexToModel(column) == VALUE ? model.rows.get(convertRowIndexToModel(row)) : null;
    }

    /** One value. */
    @Getter
    @RequiredArgsConstructor
    public static final class Row<T>
    {
        private final String name;
        /** The descriptor of the declared type. */
        private final String type;
        private final String value;
        private final boolean editable;
        /** Whether the value refers to an object that can be shown. */
        private final boolean followable;
        /** Whether the value may become null although no other value can be typed for it. */
        private final boolean nullable;
        /** What the row was made from. */
        private final T source;
    }

    private static final class Rows<T> extends AbstractTableModel
    {
        private static final String[] COLUMNS = {"Field", "Type", "Value"};

        private final BiConsumer<Row<T>, String> onEdited;
        private List<Row<T>> rows = List.of();

        private Rows(BiConsumer<Row<T>, String> onEdited)
        {
            this.onEdited = onEdited;
        }

        @Override
        public int getRowCount()
        {
            return rows.size();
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
        public Object getValueAt(int row, int column)
        {
            Row<T> shown = rows.get(row);
            return column == 0 ? shown.name : column == 1 ? TypeNames.simple(shown.type) : shown.value;
        }

        @Override
        public boolean isCellEditable(int row, int column)
        {
            return column == VALUE && rows.get(row).editable;
        }

        @Override
        public void setValueAt(Object value, int row, int column)
        {
            if (!rows.get(row).value.equals(value))
            {
                onEdited.accept(rows.get(row), String.valueOf(value));
            }
        }
    }

    private final class Mouse extends MouseAdapter
    {
        private final BiConsumer<Row<T>, String> onEdited;
        private final Consumer<Row<T>> onFollowed;

        private Mouse(BiConsumer<Row<T>, String> onEdited, Consumer<Row<T>> onFollowed)
        {
            this.onEdited = onEdited;
            this.onFollowed = onFollowed;
        }

        @Override
        public void mouseClicked(MouseEvent e)
        {
            Row<T> row = valueAt(e.getPoint());
            if (e.getButton() == MouseEvent.BUTTON1 && row != null && row.followable)
            {
                onFollowed.accept(row);
            }
        }

        @Override
        public void mouseMoved(MouseEvent e)
        {
            Row<T> row = valueAt(e.getPoint());
            setCursor(row != null && row.followable ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
        }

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

        private void showMenu(MouseEvent e)
        {
            int index = rowAtPoint(e.getPoint());
            if (!e.isPopupTrigger() || index < 0)
            {
                return;
            }
            setRowSelectionInterval(index, index);
            Row<T> row = model.rows.get(convertRowIndexToModel(index));
            boolean isNull = NULL.equals(row.value);
            int scanType = LiveProtocol.scanTypeOf(row.type);

            JPopupMenu menu = new JPopupMenu();
            JMenuItem scan = new JMenuItem("Scan for This Value");
            scan.setEnabled(scanType >= 0 && !isNull);
            scan.addActionListener(chosen -> EventBus.getInstance().post(new ScanSeedEvent(LiveFieldTable.this, scanType, row.value, "")));
            menu.add(scan);
            JMenuItem setNull = new JMenuItem("Set to null");
            setNull.setEnabled(row.nullable && !isNull);
            setNull.addActionListener(chosen -> onEdited.accept(row, NULL));
            menu.add(setNull);
            menu.show(LiveFieldTable.this, e.getX(), e.getY());
        }
    }

    private final class ValueRenderer extends DefaultTableCellRenderer
    {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            setForeground(isSelected ? JStudioTheme.getTextPrimary() : colorOf(model.rows.get(convertRowIndexToModel(row))));
            setBackground(isSelected ? JStudioTheme.getSelection() : JStudioTheme.getBgSecondary());
            return this;
        }

        private Color colorOf(Row<T> row)
        {
            if (row.followable)
            {
                return JStudioTheme.getAccent();
            }
            if (NULL.equals(row.value))
            {
                return JStudioTheme.getTextDisabled();
            }
            return row.value.startsWith("\"") || row.value.startsWith("'") ? JStudioTheme.getSuccess() : JStudioTheme.getTextPrimary();
        }
    }
}
