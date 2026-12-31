package com.tonic.ui.properties;

import com.tonic.util.DescriptorParser;
import com.tonic.util.VisibleText;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.simulation.metrics.ComplexityMetrics;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.type.AccessFlags;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.swing.Box;

/** The properties tool window: class, method and field tabs of attributes, over a details area. */
public class PropertiesPanel extends ThemedJPanel
{

    private final JTabbedPane tabbedPane;
    private final JPanel classPanel;
    private final JPanel methodPanel;
    private final JPanel fieldPanel;
    private final JTextArea detailsArea;
    private final LatestLoad complexity = new LatestLoad();

    /** Builds the tabs and details area in their empty state. */
    public PropertiesPanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());

        tabbedPane = new JTabbedPane(JTabbedPane.TOP);

        classPanel = createPropertiesGrid();
        tabbedPane.addTab("Class", classPanel);

        methodPanel = createPropertiesGrid();
        tabbedPane.addTab("Method", methodPanel);

        fieldPanel = createPropertiesGrid();
        tabbedPane.addTab("Field", fieldPanel);

        add(tabbedPane, BorderLayout.CENTER);

        detailsArea = new JTextArea(5, 30);
        detailsArea.setEditable(false);
        detailsArea.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_CODE));
        detailsArea.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM));

        JScrollPane detailsScroll = new JScrollPane(detailsArea);
        detailsScroll.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()));
        add(detailsScroll, BorderLayout.SOUTH);

        showEmptyState();
    }

    private JPanel createPropertiesGrid()
    {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(JStudioTheme.getBgSecondary());
        panel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        return panel;
    }

    private void showEmptyState()
    {
        detailsArea.setText("Select a class, method, or field to view properties.");
    }

    /**
     * Shows a class's properties and brings the class tab forward.
     *
     * @param classEntry the class
     */
    public void showClass(ClassEntryModel classEntry)
    {
        updateClassPanel(classEntry);
        tabbedPane.setSelectedComponent(classPanel);
    }

    /**
     * Shows a method's properties and brings the method tab forward.
     *
     * @param method the method
     */
    public void showMethod(MethodEntryModel method)
    {
        updateMethodPanel(method);
        tabbedPane.setSelectedComponent(methodPanel);
    }

    /**
     * Shows a field's properties and brings the field tab forward.
     *
     * @param field the field
     */
    public void showField(FieldEntryModel field)
    {
        updateFieldPanel(field);
        tabbedPane.setSelectedComponent(fieldPanel);
    }

    private void updateClassPanel(ClassEntryModel classEntry)
    {
        classPanel.removeAll();
        ClassFile file = classEntry.getClassFile();
        int row = 0;
        addProperty(classPanel, row++, "Name", classEntry.getClassName());
        addProperty(classPanel, row++, "Super", classEntry.getSuperClassName());
        addProperty(classPanel, row++, "Interfaces", String.join(", ", classEntry.getInterfaceNames()));
        addProperty(classPanel, row++, "Access", describe(file.getAccess(), Modifier.classModifiers() | Modifier.INTERFACE, Map.of(AccessFlags.ACC_SYNTHETIC, "synthetic", AccessFlags.ACC_ANNOTATION, "annotation", AccessFlags.ACC_ENUM, "enum")));
        addProperty(classPanel, row++, "Version", file.getMajorVersion() + "." + file.getMinorVersion());
        addProperty(classPanel, row++, "Methods", String.valueOf(classEntry.getMethods().size()));
        addProperty(classPanel, row++, "Fields", String.valueOf(classEntry.getFields().size()));
        addProperty(classPanel, row++, "Const Pool", String.valueOf(file.getConstPool().getItems().size()));
        addFiller(classPanel, row);
        classPanel.revalidate();
        classPanel.repaint();
        detailsArea.setText("Full name: " + classEntry.getClassName().replace('/', '.') + "\nInternal name: " + classEntry.getClassName() + "\n");
    }

    private void updateMethodPanel(MethodEntryModel method)
    {
        complexity.cancel();
        methodPanel.removeAll();

        MethodEntry entry = method.getMethodEntry();
        int row = 0;
        addProperty(methodPanel, row++, "Name", entry.getName());
        addProperty(methodPanel, row++, "Descriptor", entry.getDesc());
        addProperty(methodPanel, row++, "Access", describe(entry.getAccess(), Modifier.methodModifiers(), Map.of(AccessFlags.ACC_BRIDGE, "bridge", AccessFlags.ACC_VARARGS, "varargs", AccessFlags.ACC_SYNTHETIC, "synthetic")));

        CodeAttribute code = entry.getCodeAttribute();
        if (code != null)
        {
            addProperty(methodPanel, row++, "Max Stack", String.valueOf(code.getMaxStack()));
            addProperty(methodPanel, row++, "Max Locals", String.valueOf(code.getMaxLocals()));
            addProperty(methodPanel, row++, "Code Length", String.valueOf(code.getCode().length));
            addProperty(methodPanel, row++, "Exceptions", String.valueOf(code.getExceptionTable().size()));
        }
        else
        {
            addProperty(methodPanel, row++, "Code", "None (abstract/native)");
        }

        int complexityRow = row;
        addFiller(methodPanel, complexityRow);
        if (code != null)
        {
            ConstPool constants = method.getOwner().getClassFile().getConstPool();
            complexity.run(load -> new ComplexityMetrics(new SSA(constants).lift(entry)), metrics -> addComplexity(metrics, complexityRow));
        }
        methodPanel.revalidate();
        methodPanel.repaint();

        detailsArea.setText("Signature: " + entry.getName() + entry.getDesc() + "\nReturn: " + DescriptorParser.formatReturnType(entry.getDesc()) + "\nParameters: " + DescriptorParser.formatMethodParams(entry.getDesc()) + "\n");
    }

    private void addComplexity(ComplexityMetrics metrics, int firstRow)
    {
        methodPanel.remove(methodPanel.getComponentCount() - 1);
        int row = addSeparator(methodPanel, firstRow, "Complexity");
        addProperty(methodPanel, row++, "Cyclomatic", metrics.getCyclomaticComplexity() + " (" + metrics.getComplexityRating() + ")");
        addProperty(methodPanel, row++, "Blocks", String.valueOf(metrics.getBlockCount()));
        addProperty(methodPanel, row++, "Branches", String.valueOf(metrics.getBranchCount()));
        addProperty(methodPanel, row++, "Loops", String.valueOf(metrics.getLoopCount()));
        addProperty(methodPanel, row++, "Instructions", String.valueOf(metrics.getInstructionCount()));
        addFiller(methodPanel, row);
        methodPanel.revalidate();
        methodPanel.repaint();
    }

    private static void addFiller(JPanel panel, int row)
    {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.weighty = 1;
        panel.add(Box.createGlue(), constraints);
    }

    private void updateFieldPanel(FieldEntryModel field)
    {
        fieldPanel.removeAll();

        FieldEntry entry = field.getFieldEntry();
        int row = 0;
        addProperty(fieldPanel, row++, "Name", entry.getName());
        addProperty(fieldPanel, row++, "Descriptor", entry.getDesc());
        addProperty(fieldPanel, row++, "Type", DescriptorParser.formatFieldDescriptor(entry.getDesc()));
        addProperty(fieldPanel, row++, "Access", describe(entry.getAccess(), Modifier.fieldModifiers(), Map.of(AccessFlags.ACC_SYNTHETIC, "synthetic", AccessFlags.ACC_ENUM, "enum")));

        addFiller(fieldPanel, row);

        fieldPanel.revalidate();
        fieldPanel.repaint();

        detailsArea.setText("Full signature: " + entry.getName() + " : " + entry.getDesc() + "\n");
    }

    private void addProperty(JPanel panel, int row, String label, String value)
    {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(2, 4, 2, 4);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.weightx = 0;
        JLabel labelComp = new JLabel(label + ":");
        labelComp.setForeground(JStudioTheme.getTextSecondary());
        panel.add(labelComp, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        JLabel valueComp = new JLabel(VisibleText.of(value));
        valueComp.putClientProperty("html.disable", Boolean.TRUE);
        panel.add(valueComp, gbc);
    }

    private int addSeparator(JPanel panel, int row, String title)
    {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 4, 4, 4);
        gbc.gridx = 0;
        gbc.gridy = row;
        gbc.gridwidth = 2;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        JLabel sep = new JLabel("\u2500\u2500 " + title + " \u2500\u2500");
        sep.setForeground(JStudioTheme.getTextSecondary());
        panel.add(sep, gbc);
        return row + 1;
    }

    private static String describe(int access, int modifiers, Map<Integer, String> others)
    {
        Stream<String> named = others.entrySet().stream().filter(other -> (access & other.getKey()) != 0).map(Map.Entry::getValue).sorted();
        return Stream.concat(Stream.of(Modifier.toString(access & modifiers)), named).filter(name -> !name.isEmpty()).collect(Collectors.joining(" "));
    }
}
