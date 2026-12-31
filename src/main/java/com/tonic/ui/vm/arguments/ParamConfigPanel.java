package com.tonic.ui.vm.arguments;

import com.tonic.service.vm.arguments.ObjectSpec;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.service.vm.arguments.ValueMode;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.util.DescriptorParser;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/** The row that edits what is passed for one parameter, field or receiver: a typed value, an object or null, and what is fuzzed. */
public final class ParamConfigPanel extends ThemedJPanel
{

    private static final int NAME_WIDTH = 150;
    private static final int MODE_WIDTH = 80;
    private static final String OUTLINE = "JComponent.outline";

    private final String name;
    private final String type;
    private final boolean fuzzing;
    private final JComboBox<ValueMode> modes = new JComboBox<>();
    private final JTextField valueField = new JTextField();
    private final JLabel summary = new JLabel();
    private final JPanel valueArea = new JPanel(new BorderLayout());
    private final JButton editButton = new JButton();
    private ObjectSpec object;

    /**
     * Creates the row.
     *
     * @param spec what it shows first
     * @param nullable whether null can be chosen
     * @param fuzzing whether the values can be fuzzed
     */
    public ParamConfigPanel(ParamSpec spec, boolean nullable, boolean fuzzing)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout(UIConstants.SPACING_SMALL, 0));
        this.name = spec.getName();
        this.type = spec.getTypeDescriptor();
        this.fuzzing = fuzzing;
        setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL));
        addModes(nullable);

        JLabel label = new JLabel(DescriptorParser.formatFieldDescriptor(type) + " " + name);
        label.setToolTipText(type);
        label.setPreferredSize(new Dimension(NAME_WIDTH, label.getPreferredSize().height));
        add(label, BorderLayout.WEST);

        valueArea.setOpaque(false);
        add(valueArea, BorderLayout.CENTER);

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIConstants.SPACING_SMALL, 0));
        controls.setOpaque(false);
        modes.setPreferredSize(new Dimension(MODE_WIDTH, modes.getPreferredSize().height));
        modes.setVisible(modes.getItemCount() > 1);
        controls.add(editButton);
        controls.add(modes);
        add(controls, BorderLayout.EAST);

        Typing.onTyped(valueField, () -> valueField.putClientProperty(OUTLINE, null));
        modes.addActionListener(e -> showMode());
        editButton.addActionListener(e -> edit());
        load(spec);
        setMaximumSize(new Dimension(Integer.MAX_VALUE, getPreferredSize().height));
    }

    /** @return the name of what the row edits */
    public String getParameterName()
    {
        return name;
    }

    private void addModes(boolean nullable)
    {
        if (fuzzing && ParamSpec.canFuzz(type))
        {
            modes.addItem(ValueMode.FUZZ);
        }
        if (ValueParser.canType(type))
        {
            modes.addItem(ValueMode.FIXED);
        }
        if (type.startsWith("L") && !ParamSpec.canFuzz(type))
        {
            modes.addItem(ValueMode.OBJECT_SPEC);
        }
        if (nullable && type.length() > 1)
        {
            modes.addItem(ValueMode.NULL);
        }
    }

    /**
     * Shows a spec of the same type.
     *
     * @param spec the spec
     */
    public void load(ParamSpec spec)
    {
        object = spec.getNestedObjectSpec();
        valueField.setText(spec.getMode() == ValueMode.FIXED ? ValueParser.describe(spec.getFixedValue()) : ValueParser.describe(ParamSpec.initial(name, type, false).getFixedValue()));
        modes.setSelectedItem(spec.getMode());
        showMode();
    }

    /**
     * Reads what the user entered, and marks the row when that is not possible.
     *
     * @return the spec
     * @throws ValueParseException if the text is not a value of the type, or no object was described
     */
    public ParamSpec read() throws ValueParseException
    {
        try
        {
            return readSpec();
        }
        catch (ValueParseException e)
        {
            valueField.putClientProperty(OUTLINE, "error");
            throw new ValueParseException(name + ": " + e.getMessage());
        }
    }

    private ParamSpec readSpec() throws ValueParseException
    {
        switch (mode())
        {
            case FIXED:
                return ParamSpec.fixed(name, type, ValueParser.parse(valueField.getText(), type));
            case FUZZ:
                return ParamSpec.fuzz(name, type);
            case OBJECT_SPEC:
                if (object == null)
                {
                    throw new ValueParseException("choose how to make the " + DescriptorParser.formatFieldDescriptor(type));
                }
                return ParamSpec.object(name, type, object);
            default:
                return ParamSpec.nullValue(name, type);
        }
    }

    private ValueMode mode()
    {
        return (ValueMode) modes.getSelectedItem();
    }

    private void showMode()
    {
        ValueMode mode = mode();
        valueArea.removeAll();
        valueArea.add(mode == ValueMode.FIXED ? valueField : summary);
        summary.setText(describeMode());
        editButton.setText(mode == ValueMode.OBJECT_SPEC ? "Configure..." : "Edit...");
        editButton.setVisible(mode == ValueMode.OBJECT_SPEC || mode == ValueMode.FIXED && type.startsWith("["));
        revalidate();
        repaint();
    }

    private String describeMode()
    {
        switch (mode())
        {
            case FUZZ:
                return "generated values";
            case OBJECT_SPEC:
                return object == null ? "not configured" : object.getSummary();
            default:
                return "null";
        }
    }

    private void edit()
    {
        if (mode() == ValueMode.OBJECT_SPEC)
        {
            ObjectSpec edited = ObjectBuilderDialog.show(SwingUtilities.getWindowAncestor(this), type.substring(1, type.length() - 1), object, fuzzing);
            object = edited != null ? edited : object;
        }
        else
        {
            editArray();
        }
        showMode();
    }

    private void editArray()
    {
        Object[] elements;
        try
        {
            elements = (Object[]) ValueParser.parse(valueField.getText(), type);
        }
        catch (ValueParseException e)
        {
            elements = null;
        }
        Object[] edited = ArrayEditorDialog.show(SwingUtilities.getWindowAncestor(this), type.substring(1), elements);
        if (edited != null)
        {
            valueField.setText(ValueParser.describe(edited));
        }
    }
}
