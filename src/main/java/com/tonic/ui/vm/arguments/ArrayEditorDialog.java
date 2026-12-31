package com.tonic.ui.vm.arguments;

import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.util.DescriptorParser;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Window;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.DefaultTableModel;

/** Edits the elements of an array in a table, one row each. */
public final class ArrayEditorDialog extends JDialog
{

    private static final Dimension SIZE = new Dimension(420, 360);

    private final String componentType;
    private final DefaultTableModel model = new DefaultTableModel(new String[]{"Element"}, 0);
    private final JTable table = new JTable(model);
    private final JLabel problem = new JLabel(" ");
    private Object[] result;

    private ArrayEditorDialog(Window owner, String componentType, Object[] elements)
    {
        super(owner, "Edit " + DescriptorParser.formatFieldDescriptor("[" + componentType), ModalityType.APPLICATION_MODAL);
        this.componentType = componentType;
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.putClientProperty("terminateEditOnFocusLost", true);
        for (Object element : elements)
        {
            model.addRow(new Object[]{ValueParser.describe(element)});
        }

        JPanel content = new JPanel(new BorderLayout(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        content.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        content.add(new JScrollPane(table), BorderLayout.CENTER);
        content.add(createRowButtons(), BorderLayout.EAST);
        content.add(createBottom(), BorderLayout.SOUTH);
        setContentPane(content);
        setSize(SIZE);
        setLocationRelativeTo(owner);
    }

    private JPanel createRowButtons()
    {
        JPanel column = new JPanel(new GridLayout(0, 1, 0, UIConstants.SPACING_SMALL));
        column.add(createButton("Add", this::add));
        column.add(createButton("Remove", this::remove));
        column.add(createButton("Up", () -> move(-1)));
        column.add(createButton("Down", () -> move(1)));
        JPanel top = new JPanel(new BorderLayout());
        top.add(column, BorderLayout.NORTH);
        return top;
    }

    private JPanel createBottom()
    {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIConstants.SPACING_SMALL, 0));
        JButton confirm = createButton("OK", this::confirm);
        buttons.add(confirm);
        buttons.add(createButton("Cancel", this::dispose));
        getRootPane().setDefaultButton(confirm);
        problem.putClientProperty("FlatLaf.styleClass", "small");
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(problem, BorderLayout.NORTH);
        bottom.add(buttons, BorderLayout.SOUTH);
        return bottom;
    }

    private static JButton createButton(String text, Runnable action)
    {
        JButton button = new JButton(text);
        button.addActionListener(e -> action.run());
        return button;
    }

    private void add()
    {
        finishEditing();
        model.addRow(new Object[]{ValueParser.describe(ParamSpec.initial("element", componentType, false).getFixedValue())});
        select(model.getRowCount() - 1);
        table.editCellAt(model.getRowCount() - 1, 0);
        table.getEditorComponent().requestFocusInWindow();
    }

    private void remove()
    {
        finishEditing();
        int row = table.getSelectedRow();
        if (row >= 0)
        {
            model.removeRow(row);
            select(Math.min(row, model.getRowCount() - 1));
        }
    }

    private void move(int distance)
    {
        finishEditing();
        int row = table.getSelectedRow();
        if (row >= 0 && row + distance >= 0 && row + distance < model.getRowCount())
        {
            model.moveRow(row, row, row + distance);
            select(row + distance);
        }
    }

    private void select(int row)
    {
        if (row >= 0)
        {
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    private void finishEditing()
    {
        if (table.isEditing())
        {
            table.getCellEditor().stopCellEditing();
        }
    }

    private void confirm()
    {
        finishEditing();
        Object[] elements = new Object[model.getRowCount()];
        for (int row = 0; row < elements.length; row++)
        {
            try
            {
                elements[row] = ValueParser.parse((String) model.getValueAt(row, 0), componentType);
            }
            catch (ValueParseException e)
            {
                select(row);
                problem.setText("Row " + (row + 1) + ": " + e.getMessage());
                return;
            }
        }
        result = elements;
        dispose();
    }

    /**
     * Lets the user edit an array and waits until that is done.
     *
     * @param owner the window the dialog belongs to
     * @param componentType the descriptor of the element type
     * @param elements the elements to start with, or null for none
     * @return the new elements, or null if the user cancelled
     */
    public static Object[] show(Window owner, String componentType, Object[] elements)
    {
        ArrayEditorDialog dialog = new ArrayEditorDialog(owner, componentType, elements != null ? elements : new Object[0]);
        dialog.setVisible(true);
        return dialog.result;
    }
}
