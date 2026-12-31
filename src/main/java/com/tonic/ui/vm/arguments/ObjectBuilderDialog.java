package com.tonic.ui.vm.arguments;

import com.tonic.service.vm.arguments.ConstructionMode;
import com.tonic.service.vm.arguments.ObjectSpec;
import com.tonic.service.vm.arguments.ObjectTemplate;
import com.tonic.service.vm.arguments.ObjectTemplateManager;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.live.value.ValueParseException;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import lombok.AllArgsConstructor;

/** Lets the user say how to make an object: by a constructor or a static method of its class, from field values, or as a saved template does. */
public final class ObjectBuilderDialog extends JDialog
{

    private static final int ACC_STATIC = 0x0008;
    private static final int ACC_ABSTRACT = 0x0400;
    private static final Dimension SIZE = new Dimension(640, 480);

    private final String typeName;
    private final boolean fuzzing;
    private final JComboBox<ConstructionMode> modes = new JComboBox<>();
    private final CardLayout cards = new CardLayout();
    private final JPanel cardPanel = new JPanel(cards);
    private final JComboBox<Creator> constructors = new JComboBox<>();
    private final JComboBox<Creator> factories = new JComboBox<>();
    private final JComboBox<String> templates = new JComboBox<>();
    private final JPanel constructorRows = createRows();
    private final JPanel factoryRows = createRows();
    private final JPanel fieldRows = createRows();
    private final List<ParamConfigPanel> constructorArguments = new ArrayList<>();
    private final List<ParamConfigPanel> factoryArguments = new ArrayList<>();
    private final Map<JCheckBox, ParamConfigPanel> fields = new LinkedHashMap<>();
    private final JLabel problem = new JLabel(" ");
    private ObjectSpec result;

    private ObjectBuilderDialog(Window owner, String typeName, ObjectSpec existing, boolean fuzzing)
    {
        super(owner, "Make " + DescriptorParser.extractSimpleName(typeName), ModalityType.APPLICATION_MODAL);
        this.typeName = typeName;
        this.fuzzing = fuzzing;
        addCreators();
        ObjectTemplateManager.getInstance().getTemplateNamesForType(typeName).forEach(templates::addItem);
        addModes();

        cardPanel.add(createCallCard(constructors, constructorRows), ConstructionMode.CONSTRUCTOR.name());
        cardPanel.add(createCallCard(factories, factoryRows), ConstructionMode.FACTORY_METHOD.name());
        cardPanel.add(new JScrollPane(atTop(fieldRows)), ConstructionMode.FIELD_INJECTION.name());
        cardPanel.add(atTop(templates), ConstructionMode.TEMPLATE.name());
        cardPanel.add(new JLabel("null is passed", JLabel.CENTER), ConstructionMode.NULL.name());

        JPanel content = new JPanel(new BorderLayout(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        content.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        content.add(modes, BorderLayout.NORTH);
        content.add(cardPanel, BorderLayout.CENTER);
        content.add(createBottom(), BorderLayout.SOUTH);
        setContentPane(content);

        constructors.addActionListener(e -> showArguments(constructors, constructorRows, constructorArguments));
        factories.addActionListener(e -> showArguments(factories, factoryRows, factoryArguments));
        modes.addActionListener(e -> cards.show(cardPanel, mode().name()));
        showArguments(constructors, constructorRows, constructorArguments);
        showArguments(factories, factoryRows, factoryArguments);
        load(existing);
        setSize(SIZE);
        setLocationRelativeTo(owner);
    }

    private void addCreators()
    {
        ClassPool pool = ProjectService.getInstance().getCurrentProject().getClassPool();
        ClassFile type = pool.get(typeName);
        if (type == null)
        {
            return;
        }
        for (MethodEntry method : type.getMethods())
        {
            if (method.getName().equals("<init>") && (type.getAccess() & ACC_ABSTRACT) == 0)
            {
                constructors.addItem(new Creator(method));
            }
            else if ((method.getAccess() & ACC_STATIC) != 0 && method.getDesc().endsWith(")L" + typeName + ";"))
            {
                factories.addItem(new Creator(method));
            }
        }
        if ((type.getAccess() & ACC_ABSTRACT) == 0)
        {
            addFields(type, pool);
        }
    }

    private void addFields(ClassFile type, ClassPool pool)
    {
        List<String> added = new ArrayList<>();
        for (ClassFile declaring = type; declaring != null; declaring = declaring.getSuperClassName() == null ? null : pool.get(declaring.getSuperClassName()))
        {
            for (FieldEntry field : declaring.getFields())
            {
                if ((field.getAccess() & ACC_STATIC) == 0 && !added.contains(field.getName()))
                {
                    added.add(field.getName());
                    addField(field);
                }
            }
        }
    }

    private void addField(FieldEntry field)
    {
        JCheckBox set = new JCheckBox();
        set.setToolTipText("Set this field");
        ParamConfigPanel value = new ParamConfigPanel(ParamSpec.initial(field.getName(), field.getDesc(), fuzzing), true, fuzzing);
        fields.put(set, value);
        JPanel row = new JPanel(new BorderLayout());
        row.add(set, BorderLayout.WEST);
        row.add(value, BorderLayout.CENTER);
        fieldRows.add(row);
    }

    private void addModes()
    {
        if (constructors.getItemCount() > 0)
        {
            modes.addItem(ConstructionMode.CONSTRUCTOR);
        }
        if (factories.getItemCount() > 0)
        {
            modes.addItem(ConstructionMode.FACTORY_METHOD);
        }
        if (!fields.isEmpty())
        {
            modes.addItem(ConstructionMode.FIELD_INJECTION);
        }
        if (templates.getItemCount() > 0)
        {
            modes.addItem(ConstructionMode.TEMPLATE);
        }
        modes.addItem(ConstructionMode.NULL);
        if (constructors.getItemCount() == 0 && factories.getItemCount() == 0)
        {
            problem.setText(DescriptorParser.extractSimpleName(typeName) + " has no constructor or static method to make it with");
        }
    }

    private static JPanel createRows()
    {
        JPanel rows = new JPanel();
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        return rows;
    }

    private static JPanel atTop(JComponent component)
    {
        JPanel panel = new JPanel(new BorderLayout());
        panel.add(component, BorderLayout.NORTH);
        return panel;
    }

    private static JPanel createCallCard(JComboBox<Creator> creators, JPanel rows)
    {
        JPanel card = new JPanel(new BorderLayout(0, UIConstants.SPACING_SMALL));
        card.add(creators, BorderLayout.NORTH);
        card.add(new JScrollPane(atTop(rows)), BorderLayout.CENTER);
        return card;
    }

    private JPanel createBottom()
    {
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, UIConstants.SPACING_SMALL, 0));
        JButton confirm = createButton("OK", this::confirm);
        buttons.add(createButton("Save as Template...", this::saveAsTemplate));
        buttons.add(confirm);
        buttons.add(createButton("Cancel", this::dispose));
        getRootPane().setDefaultButton(confirm);
        JPanel bottom = new JPanel(new BorderLayout(0, UIConstants.SPACING_SMALL));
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

    private void showArguments(JComboBox<Creator> creators, JPanel rows, List<ParamConfigPanel> arguments)
    {
        rows.removeAll();
        arguments.clear();
        Creator creator = (Creator) creators.getSelectedItem();
        if (creator != null)
        {
            for (ParamSpec spec : ParamSpec.initial(creator.method.getDesc(), fuzzing))
            {
                ParamConfigPanel row = new ParamConfigPanel(spec, true, fuzzing);
                arguments.add(row);
                rows.add(row);
            }
        }
        rows.revalidate();
        rows.repaint();
    }

    private void load(ObjectSpec existing)
    {
        if (existing != null)
        {
            modes.setSelectedItem(existing.getMode());
            loadCall(existing, constructors, constructorArguments);
            loadCall(existing, factories, factoryArguments);
            templates.setSelectedItem(existing.getTemplateName());
            fields.forEach((set, value) ->
            {
                ParamSpec spec = existing.getFields().get(value.getParameterName());
                set.setSelected(spec != null);
                if (spec != null)
                {
                    value.load(spec);
                }
            });
        }
        cards.show(cardPanel, mode().name());
    }

    private static void loadCall(ObjectSpec existing, JComboBox<Creator> creators, List<ParamConfigPanel> arguments)
    {
        for (int i = 0; i < creators.getItemCount(); i++)
        {
            MethodEntry method = creators.getItemAt(i).method;
            if (method.getName().equals(existing.getMethodName()) && method.getDesc().equals(existing.getMethodDescriptor()))
            {
                creators.setSelectedIndex(i);
                for (int argument = 0; argument < arguments.size(); argument++)
                {
                    arguments.get(argument).load(existing.getArguments().get(argument));
                }
            }
        }
    }

    private ConstructionMode mode()
    {
        return (ConstructionMode) modes.getSelectedItem();
    }

    private ObjectSpec read() throws ValueParseException
    {
        switch (mode())
        {
            case CONSTRUCTOR:
                return ObjectSpec.withConstructor(typeName, ((Creator) constructors.getSelectedItem()).method.getDesc(), read(constructorArguments));
            case FACTORY_METHOD:
                MethodEntry factory = ((Creator) factories.getSelectedItem()).method;
                return ObjectSpec.withFactory(typeName, factory.getName(), factory.getDesc(), read(factoryArguments));
            case FIELD_INJECTION:
                Map<String, ParamSpec> set = new LinkedHashMap<>();
                for (Map.Entry<JCheckBox, ParamConfigPanel> field : fields.entrySet())
                {
                    if (field.getKey().isSelected())
                    {
                        set.put(field.getValue().getParameterName(), field.getValue().read());
                    }
                }
                return ObjectSpec.withFields(typeName, set);
            case TEMPLATE:
                return ObjectSpec.fromTemplate(typeName, (String) templates.getSelectedItem());
            default:
                return ObjectSpec.nullSpec(typeName);
        }
    }

    private static List<ParamSpec> read(List<ParamConfigPanel> rows) throws ValueParseException
    {
        List<ParamSpec> specs = new ArrayList<>();
        for (ParamConfigPanel row : rows)
        {
            specs.add(row.read());
        }
        return specs;
    }

    private void confirm()
    {
        try
        {
            result = read();
            dispose();
        }
        catch (ValueParseException e)
        {
            problem.setText(e.getMessage());
        }
    }

    private void saveAsTemplate()
    {
        try
        {
            ObjectSpec spec = read();
            String name = JOptionPane.showInputDialog(this, "Template name:", "Save as Template", JOptionPane.PLAIN_MESSAGE);
            if (name != null && !name.isBlank())
            {
                ObjectTemplateManager.getInstance().saveTemplate(new ObjectTemplate(name.trim(), spec));
                problem.setText("Saved as " + name.trim() + " until JStudio is closed");
            }
        }
        catch (ValueParseException e)
        {
            problem.setText(e.getMessage());
        }
    }

    /**
     * Shows the dialog and waits until the user is done.
     *
     * @param owner the window the dialog belongs to
     * @param typeName the class's internal name, with slashes
     * @param existing the spec to start with, or null for none
     * @param fuzzing whether the values the object is made from can be fuzzed
     * @return the spec, or null if the user cancelled
     */
    public static ObjectSpec show(Window owner, String typeName, ObjectSpec existing, boolean fuzzing)
    {
        ObjectBuilderDialog dialog = new ObjectBuilderDialog(owner, typeName, existing, fuzzing);
        dialog.setVisible(true);
        return dialog.result;
    }

    /** A constructor or static method in a list. */
    @AllArgsConstructor
    private static final class Creator
    {

        private final MethodEntry method;

        @Override
        public String toString()
        {
            String name = method.getName().equals("<init>") ? "new " + DescriptorParser.extractSimpleName(method.getOwnerName()) : method.getName();
            return name + "(" + DescriptorParser.formatMethodParams(method.getDesc()) + ")";
        }
    }
}
