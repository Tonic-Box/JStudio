package com.tonic.ui.transform;

import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.IRPrinter;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectEdits;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** The transform tool window: pick a class and method, tick transforms, and preview or apply them with before and after views. */
public class TransformPanel extends ThemedJPanel
{

    private final ProjectModel project;
    private final Map<SsaTransform, JCheckBox> choices = new EnumMap<>(SsaTransform.class);
    private final LatestLoad preview = new LatestLoad();
    private final JTextArea beforeArea = codeArea();
    private final JTextArea afterArea = codeArea();
    private JLabel statusLabel;

    private JLabel classLabel;
    private JComboBox<MethodEntryModel> methodComboBox;

    private ClassEntryModel selectedClass;
    private MethodEntryModel selectedMethod;

    /**
     * Builds the target picker, transform list, before and after views and status line.
     *
     * @param project the project the transforms change
     */
    public TransformPanel(ProjectModel project)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.project = project;

        JPanel targetPanel = createTargetPanel();
        add(targetPanel, BorderLayout.NORTH);

        JPanel transformListPanel = createTransformListPanel();

        JSplitPane previewSplit = createPreviewPanel();

        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, transformListPanel, previewSplit);
        mainSplit.setDividerLocation(250);
        add(mainSplit, BorderLayout.CENTER);

        JPanel bottomPanel = createBottomPanel();
        add(bottomPanel, BorderLayout.SOUTH);
    }

    private JPanel createTargetPanel()
    {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.X_AXIS));
        panel.setBackground(JStudioTheme.getBgSecondary());
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        JLabel classLabelTitle = new JLabel("Class:");
        classLabelTitle.setForeground(JStudioTheme.getTextSecondary());
        panel.add(classLabelTitle);
        panel.add(Box.createHorizontalStrut(8));

        classLabel = new JLabel("(none selected)");
        classLabel.setForeground(JStudioTheme.getAccent());
        panel.add(classLabel);
        panel.add(Box.createHorizontalStrut(16));

        JLabel methodLabelTitle = new JLabel("Method:");
        methodLabelTitle.setForeground(JStudioTheme.getTextSecondary());
        panel.add(methodLabelTitle);
        panel.add(Box.createHorizontalStrut(8));

        methodComboBox = new JComboBox<>();
        methodComboBox.setRenderer(new MethodComboRenderer());
        methodComboBox.addActionListener(e ->
        {
            if (methodComboBox.getSelectedItem() instanceof MethodEntryModel)
            {
                selectedMethod = (MethodEntryModel) methodComboBox.getSelectedItem();
                updateStatusLabel();
                beforeArea.setText("");
                afterArea.setText("");
            }
        });
        panel.add(methodComboBox);
        panel.add(Box.createHorizontalGlue());

        return panel;
    }

    private JPanel createBottomPanel()
    {
        JPanel bottomPanel = new JPanel();
        bottomPanel.setLayout(new BoxLayout(bottomPanel, BoxLayout.X_AXIS));
        bottomPanel.setBackground(JStudioTheme.getBgSecondary());
        bottomPanel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(8, 8, 8, 8)));

        addButton(bottomPanel, "Preview", 8, this::preview);
        addButton(bottomPanel, "Apply to Method", 8, this::applyToMethod);
        addButton(bottomPanel, "Apply to Class", 8, this::applyToClass);
        addButton(bottomPanel, "Apply to All Classes", 16, this::applyToAllClasses);

        statusLabel = new JLabel("Select a class to transform.");
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        bottomPanel.add(statusLabel);
        bottomPanel.add(Box.createHorizontalGlue());

        return bottomPanel;
    }

    private JPanel createTransformListPanel()
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(JStudioTheme.getBgSecondary());
        panel.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));

        JLabel header = new JLabel("SSA Transforms");
        header.setBorder(BorderFactory.createEmptyBorder(4, 4, 8, 4));
        panel.add(header, BorderLayout.NORTH);

        JPanel checkboxPanel = new JPanel(new GridLayout(0, 1, 2, 2));
        checkboxPanel.setBackground(JStudioTheme.getBgSecondary());

        for (SsaTransform transform : SsaTransform.values())
        {
            JCheckBox choice = new JCheckBox(transform.getTitle(), transform.isStandard());
            choice.setToolTipText(transform.getDescription());
            choices.put(transform, choice);
            checkboxPanel.add(choice);
        }

        JScrollPane scrollPane = new JScrollPane(checkboxPanel);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getVerticalScrollBar().setUnitIncrement(15);
        panel.add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel();
        buttonPanel.setLayout(new BoxLayout(buttonPanel, BoxLayout.X_AXIS));
        buttonPanel.setBackground(JStudioTheme.getBgSecondary());
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(4, 0, 4, 0));

        addButton(buttonPanel, "All", 4, () -> tick(transform -> true));
        addButton(buttonPanel, "None", 4, () -> tick(transform -> false));
        addButton(buttonPanel, "Standard", 0, () -> tick(SsaTransform::isStandard));
        buttonPanel.add(Box.createHorizontalGlue());

        panel.add(buttonPanel, BorderLayout.SOUTH);

        return panel;
    }

    private static void addButton(JPanel panel, String text, int gap, Runnable action)
    {
        JButton button = new JButton(text);
        button.setBackground(JStudioTheme.getBgTertiary());
        button.addActionListener(e -> action.run());
        panel.add(button);
        panel.add(Box.createHorizontalStrut(gap));
    }

    private static JTextArea codeArea()
    {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_CODE));
        return area;
    }

    private static JPanel titled(String title, JTextArea area)
    {
        JLabel label = new JLabel(title);
        label.setForeground(JStudioTheme.getTextSecondary());
        label.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        JPanel panel = new ThemedJPanel(ThemedJPanel.BackgroundStyle.TERTIARY, new BorderLayout());
        panel.add(label, BorderLayout.NORTH);
        panel.add(new ThemedJScrollPane(area), BorderLayout.CENTER);
        return panel;
    }

    private JSplitPane createPreviewPanel()
    {
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, titled("Before", beforeArea), titled("After", afterArea));
        split.setDividerLocation(300);
        return split;
    }

    private void tick(Predicate<SsaTransform> wanted)
    {
        choices.forEach((transform, choice) -> choice.setSelected(wanted.test(transform)));
    }

    /**
     * Targets a class, filling the method picker with its methods that have code and selecting the first.
     *
     * @param classEntry the class, or null for none
     */
    public void setClass(ClassEntryModel classEntry)
    {
        this.selectedClass = classEntry;
        this.selectedMethod = null;

        if (classEntry != null)
        {
            classLabel.setText(classEntry.getSimpleName());
        }
        else
        {
            classLabel.setText("(none selected)");
        }

        methodComboBox.removeAllItems();
        if (classEntry != null)
        {
            for (MethodEntryModel method : classEntry.getMethods())
            {
                if (method.getMethodEntry().getCodeAttribute() != null)
                {
                    methodComboBox.addItem(method);
                }
            }
            if (methodComboBox.getItemCount() > 0)
            {
                methodComboBox.setSelectedIndex(0);
                selectedMethod = (MethodEntryModel) methodComboBox.getSelectedItem();
            }
        }

        beforeArea.setText("");
        afterArea.setText("");
        updateStatusLabel();
    }

    /**
     * Ticks one transform and clears every other.
     *
     * @param wanted the transform
     */
    public void selectOnly(SsaTransform wanted)
    {
        tick(transform -> transform == wanted);
    }

    private void updateStatusLabel()
    {
        if (selectedClass == null)
        {
            statusLabel.setText("No class selected. Open a class first.");
        }
        else if (selectedMethod == null)
        {
            statusLabel.setText("Class: " + selectedClass.getSimpleName() + " - Select a method");
        }
        else
        {
            statusLabel.setText("Ready: " + selectedClass.getSimpleName() + "." + selectedMethod.getMethodEntry().getName() + "()");
        }
    }

    /** Shows the selected method before and after the ticked transforms, without changing it. */
    public void preview()
    {
        MethodEntryModel target = selectedMethodNow();
        if (target == null || target.getMethodEntry().getCodeAttribute() == null)
        {
            statusLabel.setText(target == null ? "No method selected." : "Method has no code (abstract or native).");
            return;
        }

        MethodEntry method = target.getMethodEntry();
        List<SsaTransform> transforms = tickedTransforms();
        statusLabel.setText("Generating preview...");

        preview.run(load ->
        {
            SSA ssa = pipeline(method, transforms);
            String before = IRPrinter.format(new SSA(method.getClassFile().getConstPool()).lift(method));
            IRMethod after = ssa.lift(method);
            ssa.runTransforms(after);
            return List.of(before, IRPrinter.format(after));
        }, texts ->
        {
            beforeArea.setText(texts.get(0));
            afterArea.setText(texts.get(1));
            beforeArea.setCaretPosition(0);
            afterArea.setCaretPosition(0);
            statusLabel.setText("Preview generated.");
        }, failure -> statusLabel.setText("Preview failed: " + Failures.describe(failure)));
    }

    /** Applies the ticked transforms to the selected method. */
    public void applyToMethod()
    {
        MethodEntryModel target = selectedMethod;
        if (target == null || target.getMethodEntry().getCodeAttribute() == null)
        {
            statusLabel.setText(target == null ? "No method selected." : "Method has no code (abstract or native).");
            return;
        }
        List<SsaTransform> transforms = tickedTransforms();
        apply("Transform " + target.getName(), edited ->
        {
            MethodEntryModel current = edited.current(target);
            transform(current, transforms);
            current.getOwner().bytecodeChanged();
            return "Transforms applied to " + target.getName();
        });
    }

    /** Applies the ticked transforms to all methods of the selected class except its constructors and static initializer. */
    public void applyToClass()
    {
        ClassEntryModel target = selectedClass;
        if (target == null)
        {
            statusLabel.setText("No class selected.");
            return;
        }
        List<SsaTransform> transforms = tickedTransforms();
        apply("Transform " + target.getSimpleName(), edited -> "Transforms applied to " + transformClass(edited.current(target), transforms) + " methods in " + target.getSimpleName());
    }

    /** Applies the ticked transforms to the methods of every class of the user's, except constructors and static initializers. */
    public void applyToAllClasses()
    {
        List<SsaTransform> transforms = tickedTransforms();
        apply("Transform all classes", edited ->
        {
            int methods = 0;
            int classes = 0;
            for (ClassEntryModel entry : edited.getUserClasses())
            {
                int transformed = transformClass(entry, transforms);
                methods += transformed;
                classes += transformed > 0 ? 1 : 0;
            }
            return "Transforms applied to " + methods + " methods across " + classes + " classes";
        });
    }

    private void apply(String label, ProjectEdits.Edit<String, ?> edit)
    {
        statusLabel.setText(label + "...");
        BackgroundEdit.start(this, project, label, Snapshot.Trigger.TRANSFORM, edit, statusLabel::setText, () -> statusLabel.setText(label + " failed."));
    }

    private MethodEntryModel selectedMethodNow()
    {
        return selectedMethod == null ? null : selectedMethod.getOwner().getMethod(selectedMethod.getName(), selectedMethod.getDescriptor());
    }

    private List<SsaTransform> tickedTransforms()
    {
        return choices.keySet().stream().filter(transform -> choices.get(transform).isSelected()).collect(Collectors.toList());
    }

    private static void transform(MethodEntryModel target, List<SsaTransform> transforms)
    {
        MethodEntry method = target.getMethodEntry();
        pipeline(method, transforms).transform(method);
    }

    private static int transformClass(ClassEntryModel entry, List<SsaTransform> transforms)
    {
        int transformed = 0;
        for (MethodEntryModel method : entry.getMethods())
        {
            if (method.getMethodEntry().getCodeAttribute() == null || method.getName().startsWith("<"))
            {
                continue;
            }
            try
            {
                transform(method, transforms);
                transformed++;
            }
            catch (RuntimeException e)
            {
                ConsoleLogService.getInstance().error("Failed to transform " + entry.getClassName() + "." + method.getName(), e);
            }
        }
        if (transformed > 0)
        {
            entry.bytecodeChanged();
        }
        return transformed;
    }

    private static SSA pipeline(MethodEntry method, List<SsaTransform> transforms)
    {
        SSA pipeline = new SSA(method.getClassFile().getConstPool());
        transforms.forEach(transform -> transform.addTo(pipeline));
        return pipeline;
    }

    private static class MethodComboRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);

            if (value instanceof MethodEntryModel)
            {
                MethodEntryModel method = (MethodEntryModel) value;
                MethodEntry entry = method.getMethodEntry();
                setText(entry.getName() + entry.getDesc());
            }

            setBackground(isSelected ? JStudioTheme.getSelection() : JStudioTheme.getBgTertiary());
            setForeground(JStudioTheme.getTextPrimary());

            return this;
        }
    }
}
