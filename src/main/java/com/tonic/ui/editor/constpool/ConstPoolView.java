package com.tonic.ui.editor.constpool;

import com.tonic.model.ClassEntryModel;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.editor.view.AbstractEditorView;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.SyntaxColors;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** The constants of a class, in a table that can be filtered. */
public class ConstPoolView extends AbstractEditorView
{

    private static final String ANY_TYPE = "All";
    private static final String[] TYPES = {ANY_TYPE, "Utf8", "Integer", "Float", "Long", "Double", "Class", "String", "FieldRef", "MethodRef", "InterfaceRef", "NameAndType", "MethodHandle", "MethodType", "Dynamic", "InvokeDynamic", "Package", "Module"};

    private static final Map<String, Color> TYPE_COLORS = Map.ofEntries(
            Map.entry("Utf8", SyntaxColors.getJavaString()),
            Map.entry("String", SyntaxColors.getJavaString()),
            Map.entry("Integer", SyntaxColors.getJavaNumber()),
            Map.entry("Float", SyntaxColors.getJavaNumber()),
            Map.entry("Long", SyntaxColors.getJavaNumber()),
            Map.entry("Double", SyntaxColors.getJavaNumber()),
            Map.entry("Class", SyntaxColors.getJavaType()),
            Map.entry("FieldRef", SyntaxColors.getBcField()),
            Map.entry("MethodRef", SyntaxColors.getBcInvoke()),
            Map.entry("InterfaceRef", SyntaxColors.getBcInvoke()),
            Map.entry("NameAndType", JStudioTheme.getInfo()),
            Map.entry("MethodHandle", SyntaxColors.getJavaKeyword()),
            Map.entry("MethodType", SyntaxColors.getJavaKeyword()),
            Map.entry("Dynamic", JStudioTheme.getWarning()),
            Map.entry("InvokeDynamic", JStudioTheme.getWarning()));

    private final ClassEntryModel classEntry;
    private final JComboBox<String> typeFilter = new JComboBox<>(TYPES);
    private final JTextField searchField = new JTextField(20);
    private final JLabel status = new JLabel(" ");
    private final ResultsTable<ConstPoolEntry> table = new ResultsTable<>(List.of(
            ResultsColumn.number("#", 60, ConstPoolEntry::getIndex, (cell, entry) -> cell.setHorizontalAlignment(SwingConstants.TRAILING)),
            ResultsColumn.text("Type", 110, ConstPoolEntry::getType, (cell, entry) -> cell.setForeground(TYPE_COLORS.getOrDefault(entry.getType(), JStudioTheme.getTextPrimary()))),
            ResultsColumn.text("Value", 700, ConstPoolEntry::getValue)));

    /**
     * Creates the view; the constants are read when it is shown.
     *
     * @param classEntry the class to show
     */
    public ConstPoolView(ClassEntryModel classEntry)
    {
        this.classEntry = classEntry;
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.onArranged(this::showStatus);
        status.setForeground(JStudioTheme.getTextSecondary());
        status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(createToolbar(), BorderLayout.NORTH);
        add(loadingOverlay.over(new ThemedJScrollPane(table)), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    private JPanel createToolbar()
    {
        typeFilter.setPreferredSize(new Dimension(130, 24));
        typeFilter.addActionListener(e -> filter());
        Typing.onTyped(searchField, this::filter);

        JPanel toolbar = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        toolbar.add(new JLabel("Type:"));
        toolbar.add(typeFilter);
        toolbar.add(new JLabel("Search:"));
        toolbar.add(searchField);
        return toolbar;
    }

    @Override
    protected void startLoading()
    {
        load("Reading the constant pool...", load -> ConstPoolReader.read(classEntry.getClassFile().getConstPool()), table::setResults);
    }

    private void filter()
    {
        String type = (String) typeFilter.getSelectedItem();
        String text = searchField.getText().toLowerCase(Locale.ROOT);
        table.setFilter(ANY_TYPE.equals(type) && text.isEmpty() ? null : entry -> (ANY_TYPE.equals(type) || entry.getType().equals(type)) && entry.contains(text));
    }

    private void showStatus()
    {
        int total = table.getResults().size();
        int shown = table.getRowCount();
        status.setText(shown == total ? String.format("%,d entries", total) : String.format("%,d entries (%,d shown)", total, shown));
    }

    @Override
    public void copySelection()
    {
        copyToClipboard(table.getChosen().stream().map(entry -> String.format("#%-4d  %-15s  %s%n", entry.getIndex(), entry.getType(), entry.getValue())).collect(Collectors.joining()));
    }

    @Override
    public String getSelectedText()
    {
        List<ConstPoolEntry> chosen = table.getChosen();
        return chosen.isEmpty() ? null : chosen.stream().map(ConstPoolEntry::getValue).collect(Collectors.joining("\n"));
    }

    @Override
    public void goToLine(int line)
    {
        whenLoaded(() -> table.getResults().stream().filter(entry -> entry.getIndex() == line).findFirst().ifPresent(table::reveal));
    }

    @Override
    public void showFindDialog()
    {
        searchField.requestFocusInWindow();
        searchField.selectAll();
    }

    @Override
    public void scrollToText(String text)
    {
        if (text != null && !text.isEmpty())
        {
            searchField.setText(text);
        }
    }

    @Override
    public void setFontSize(int size)
    {
        table.setFont(JStudioTheme.getCodeFont(size));
        table.setRowHeight(size + 10);
    }
}
