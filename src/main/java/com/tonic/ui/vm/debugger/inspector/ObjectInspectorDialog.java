package com.tonic.ui.vm.debugger.inspector;

import com.tonic.yabr.analysis.execution.heap.ArrayInstance;
import com.tonic.yabr.analysis.execution.heap.ObjectInstance;
import com.tonic.yabr.analysis.execution.resolve.ClassResolver;
import com.tonic.yabr.analysis.execution.state.ConcreteValue;
import com.tonic.yabr.analysis.execution.state.ValueTag;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.vm.debugger.edit.ValueEditDialog;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** A modal dialog listing a heap object's fields; double-click opens a nested inspector for a reference or edits a primitive, refusing circular references, and a reference field's context menu sets it to null. */
public class ObjectInspectorDialog extends JDialog
{

    private static final int VALUE_COLUMN = 2;

    private final ObjectInstance object;
    private final ClassResolver classResolver;
    private final ObjectFieldEnumerator enumerator;
    private final FieldsTableModel tableModel;
    private final JTable fieldsTable;
    private final Set<Integer> visitedObjectIds;

    private final FieldEditCallback onFieldEdit;

    /** Applies a field edit made in the object inspector. */
    @FunctionalInterface
    public interface FieldEditCallback
    {
        /**
         * Sets a field on an object.
         *
         * @param object the object
         * @param owner the internal name of the class declaring the field
         * @param name the field's name
         * @param desc the field's descriptor
         * @param newValue the new value, converted to the field's type
         */
        void onFieldEdit(ObjectInstance object, String owner, String name, String desc, Object newValue);
    }

    /**
     * Builds the inspector for an object and records it as visited.
     *
     * @param owner the window that owns the dialog
     * @param object the object to inspect
     * @param classResolver resolves the object's classes
     * @param visitedObjectIds the ids of objects already open in parent inspectors, or null for none; the set is modified
     * @param onFieldEdit applies field edits, or null to make edits do nothing
     * @throws NullPointerException if the object is null
     */
    public ObjectInspectorDialog(Window owner, ObjectInstance object, ClassResolver classResolver, Set<Integer> visitedObjectIds, FieldEditCallback onFieldEdit)
    {
        super(owner, buildTitle(object), ModalityType.APPLICATION_MODAL);
        this.object = Objects.requireNonNull(object, "object");
        this.classResolver = classResolver;
        this.visitedObjectIds = visitedObjectIds != null ? visitedObjectIds : new HashSet<>();
        this.visitedObjectIds.add(object.getId());
        this.onFieldEdit = onFieldEdit;
        this.enumerator = new ObjectFieldEnumerator(classResolver);

        setLayout(new BorderLayout(10, 10));
        ((JPanel) getContentPane()).setBorder(new EmptyBorder(10, 10, 10, 10));
        getContentPane().setBackground(JStudioTheme.getBgPrimary());

        JPanel headerPanel = createHeaderPanel();
        add(headerPanel, BorderLayout.NORTH);

        tableModel = new FieldsTableModel();
        fieldsTable = createFieldsTable();

        JScrollPane scrollPane = new JScrollPane(fieldsTable);
        scrollPane.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        scrollPane.getViewport().setBackground(JStudioTheme.getBgSecondary());
        add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = createButtonPanel();
        add(buttonPanel, BorderLayout.SOUTH);

        loadFields();

        setPreferredSize(new Dimension(500, 400));
        pack();
        setLocationRelativeTo(owner);
    }

    private static String buildTitle(ObjectInstance object)
    {
        if (object == null)
        {
            return "Object Inspector - null";
        }

        String className = object.getClassName();
        int lastSlash = className.lastIndexOf('/');
        String simpleName = lastSlash >= 0 ? className.substring(lastSlash + 1) : className;

        return "Object Inspector - " + simpleName + " @" + Integer.toHexString(object.getId());
    }

    private JPanel createHeaderPanel()
    {
        JPanel panel = new JPanel(new GridLayout(0, 1, 5, 5));
        panel.setOpaque(false);

        JLabel classLabel = new JLabel("Class: " + object.getClassName().replace('/', '.'));
        classLabel.setForeground(JStudioTheme.getTextPrimary());
        classLabel.setFont(classLabel.getFont().deriveFont(Font.BOLD));
        panel.add(classLabel);

        JLabel idLabel = new JLabel("Object ID: " + object.getId() + " (0x" + Integer.toHexString(object.getId()) + ")");
        idLabel.setForeground(JStudioTheme.getTextSecondary());
        panel.add(idLabel);

        if (object instanceof ArrayInstance)
        {
            ArrayInstance array = (ArrayInstance) object;
            JLabel arrayLabel = new JLabel("Array Length: " + array.getLength());
            arrayLabel.setForeground(JStudioTheme.getTextSecondary());
            panel.add(arrayLabel);
        }

        return panel;
    }

    private JTable createFieldsTable()
    {
        JTable table = new JTable(tableModel);
        table.setBackground(JStudioTheme.getBgSecondary());
        table.setForeground(JStudioTheme.getTextPrimary());
        table.setGridColor(JStudioTheme.getBorder());
        table.setSelectionBackground(JStudioTheme.getAccent());
        table.setSelectionForeground(JStudioTheme.getTextPrimary());
        table.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        table.getTableHeader().setBackground(JStudioTheme.getBgPrimary());
        table.getTableHeader().setForeground(JStudioTheme.getTextPrimary());
        table.setRowHeight(22);

        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(1).setPreferredWidth(100);
        table.getColumnModel().getColumn(2).setPreferredWidth(200);

        table.setDefaultRenderer(Object.class, new FieldCellRenderer());

        table.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e))
                {
                    handleDoubleClick(e.getPoint());
                }
            }

            @Override
            public void mousePressed(MouseEvent e)
            {
                showReferenceMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                showReferenceMenu(e);
            }
        });

        return table;
    }

    private JPanel createButtonPanel()
    {
        JPanel panel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        panel.setOpaque(false);

        JButton closeButton = new JButton("Close");
        closeButton.setBackground(JStudioTheme.getBgSecondary());
        closeButton.setForeground(JStudioTheme.getTextPrimary());
        closeButton.setFocusPainted(false);
        closeButton.addActionListener(e -> dispose());

        panel.add(closeButton);
        return panel;
    }

    private void showReferenceMenu(MouseEvent e)
    {
        if (!e.isPopupTrigger())
        {
            return;
        }
        int row = fieldsTable.rowAtPoint(e.getPoint());
        FieldInfo field = row >= 0 ? tableModel.getFieldAt(row) : null;
        if (field == null || field.isFinal() || onFieldEdit == null || !isReference(field.getDescriptor()) || field.getValue() == null)
        {
            return;
        }
        fieldsTable.setRowSelectionInterval(row, row);
        JPopupMenu menu = new JPopupMenu();
        JMenuItem setNull = new JMenuItem("Set to null");
        setNull.addActionListener(ev ->
        {
            onFieldEdit.onFieldEdit(object, field.getOwnerClass(), field.getName(), field.getDescriptor(), null);
            loadFields();
        });
        menu.add(setNull);
        menu.show(fieldsTable, e.getX(), e.getY());
    }

    private static boolean isReference(String descriptor)
    {
        return descriptor != null && (descriptor.startsWith("L") || descriptor.startsWith("["));
    }

    private void loadFields()
    {
        List<FieldInfo> fields = enumerator.enumerate(object);
        tableModel.setFields(fields);
    }

    private void handleDoubleClick(Point point)
    {
        int row = fieldsTable.rowAtPoint(point);
        int column = fieldsTable.columnAtPoint(point);

        if (row < 0)
        {
            return;
        }

        FieldInfo field = tableModel.getFieldAt(row);
        if (field == null)
        {
            return;
        }

        ValueTag tag = field.getValueTag();

        if (tag == ValueTag.REFERENCE || tag == ValueTag.NULL)
        {
            Object rawValue = field.getValue();
            if (rawValue instanceof ObjectInstance)
            {
                ObjectInstance nestedObj = (ObjectInstance) rawValue;
                if (visitedObjectIds.contains(nestedObj.getId()))
                {
                    JOptionPane.showMessageDialog(this, "Circular reference detected.\nThis object is already being inspected.", "Circular Reference", JOptionPane.WARNING_MESSAGE);
                    return;
                }

                Set<Integer> newVisited = new HashSet<>(visitedObjectIds);
                showDialog(this, nestedObj, classResolver, newVisited, onFieldEdit);
            }
            else if (rawValue == null)
            {
                JOptionPane.showMessageDialog(this, "Field value is null. Cannot inspect null references.", "Null Reference", JOptionPane.INFORMATION_MESSAGE);
            }
            return;
        }

        if (column != VALUE_COLUMN || field.isFinal())
        {
            return;
        }

        if (!field.isEditable())
        {
            return;
        }

        ConcreteValue newValue = ValueEditDialog.showDialog(this, "Edit Field: " + field.getName(), field.getValueString(), tag);

        if (newValue != null && onFieldEdit != null)
        {
            Object converted = convertConcreteValue(newValue, field.getDescriptor());
            onFieldEdit.onFieldEdit(object, field.getOwnerClass(), field.getName(), field.getDescriptor(), converted);

            loadFields();
        }
    }

    private Object convertConcreteValue(ConcreteValue value, String descriptor)
    {
        if (value == null || value.isNull())
        {
            return null;
        }
        switch (descriptor.charAt(0))
        {
            case 'Z':
                return value.asInt() != 0;
            case 'B':
                return (byte) value.asInt();
            case 'C':
                return (char) value.asInt();
            case 'S':
                return (short) value.asInt();
            case 'I':
                return value.asInt();
            case 'J':
                return value.asLong();
            case 'F':
                return value.asFloat();
            case 'D':
                return value.asDouble();
            default:
                return value.asReference();
        }
    }

    private class FieldCellRenderer extends DefaultTableCellRenderer
    {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
        {
            super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);

            FieldInfo field = tableModel.getFieldAt(row);

            if (isSelected)
            {
                setBackground(JStudioTheme.getAccent());
            }
            else if (field != null && field.isFinal())
            {
                setBackground(JStudioTheme.getBgPrimary());
            }
            else
            {
                setBackground(JStudioTheme.getBgSecondary());
            }
            setForeground(JStudioTheme.getTextPrimary());

            if (field != null && column == VALUE_COLUMN)
            {
                ValueTag tag = field.getValueTag();
                if ((tag == ValueTag.REFERENCE || tag == ValueTag.NULL) &&
                        field.getValue() instanceof ObjectInstance)
                {
                    setForeground(JStudioTheme.getAccent());
                    setText(value + " [click to inspect]");
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }
                else if (field.isEditable() && !field.isFinal())
                {
                    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                }
            }

            return this;
        }
    }

    /**
     * Shows a top-level inspector for an object and waits until it closes; does nothing for a null object.
     *
     * @param parent a component in the owning window
     * @param object the object to inspect, or null
     * @param classResolver resolves the object's classes
     * @param onFieldEdit applies field edits, or null
     */
    public static void showDialog(Component parent, ObjectInstance object, ClassResolver classResolver, FieldEditCallback onFieldEdit)
    {
        showDialog(parent, object, classResolver, null, onFieldEdit);
    }

    /**
     * Shows an inspector for an object and waits until it closes; does nothing for a null object.
     *
     * @param parent a component in the owning window
     * @param object the object to inspect, or null
     * @param classResolver resolves the object's classes
     * @param visitedObjectIds the ids of objects already open in parent inspectors, or null for none; the set is modified
     * @param onFieldEdit applies field edits, or null
     */
    public static void showDialog(Component parent, ObjectInstance object, ClassResolver classResolver, Set<Integer> visitedObjectIds, FieldEditCallback onFieldEdit)
    {
        if (object == null)
        {
            return;
        }
        Window window = SwingUtilities.getWindowAncestor(parent);
        ObjectInspectorDialog dialog = new ObjectInspectorDialog(window, object, classResolver, visitedObjectIds, onFieldEdit);
        dialog.setVisible(true);
    }
}
