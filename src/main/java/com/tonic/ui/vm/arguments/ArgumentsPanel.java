package com.tonic.ui.vm.arguments;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.arguments.ObjectFactory;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.live.value.ValueParseException;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.service.vm.VmSupport;
import com.tonic.yabr.parser.MethodEntry;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

/** Edits what a method is called with: the object for an instance method, and a value for each parameter. */
public final class ArgumentsPanel extends ThemedJPanel
{

    private final boolean fuzzing;
    private final JPanel rows = new JPanel();
    private final List<ParamConfigPanel> parameters = new ArrayList<>();
    private ParamConfigPanel receiver;
    private MethodEntry method;

    /**
     * Creates the panel with no method.
     *
     * @param fuzzing whether values can be fuzzed
     */
    public ArgumentsPanel(boolean fuzzing)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());
        this.fuzzing = fuzzing;
        setBorder(BorderFactory.createTitledBorder("Arguments"));
        rows.setOpaque(false);
        rows.setLayout(new BoxLayout(rows, BoxLayout.Y_AXIS));
        JPanel top = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        top.add(rows, BorderLayout.NORTH);
        JScrollPane scroll = new JScrollPane(top);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(UIConstants.SPACING_LARGE);
        add(scroll, BorderLayout.CENTER);
        setMethod(null);
    }

    /**
     * Shows the rows for a method, with the values a call can start from.
     *
     * @param method the method, or null for none
     */
    public void setMethod(MethodEntry method)
    {
        this.method = method;
        rows.removeAll();
        parameters.clear();
        receiver = null;
        if (method == null)
        {
            addNote("Select a method first");
        }
        else
        {
            addRows();
        }
        rows.revalidate();
        rows.repaint();
    }

    private void addRows()
    {
        if (!VmSupport.isStatic(method))
        {
            receiver = new ParamConfigPanel(ParamSpec.receiver(method, fuzzing), false, fuzzing);
            rows.add(receiver);
        }
        for (ParamSpec spec : ParamSpec.initial(method.getDesc(), fuzzing))
        {
            ParamConfigPanel row = new ParamConfigPanel(spec, true, fuzzing);
            parameters.add(row);
            rows.add(row);
        }
        if (parameters.isEmpty())
        {
            addNote("No parameters");
        }
    }

    private void addNote(String text)
    {
        JLabel note = new JLabel(text);
        note.setEnabled(false);
        note.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        Box line = Box.createHorizontalBox();
        line.add(note);
        line.add(Box.createHorizontalGlue());
        rows.add(line);
    }

    /**
     * Reads how the object an instance method is called on is made.
     *
     * @return the spec, or null for a static method
     * @throws ValueParseException if none is configured
     */
    public ParamSpec readReceiver() throws ValueParseException
    {
        return receiver == null ? null : receiver.read();
    }

    /**
     * Reads what is passed for the parameters.
     *
     * @return one spec per parameter
     * @throws ValueParseException if a row has no valid value
     */
    public List<ParamSpec> readParameters() throws ValueParseException
    {
        List<ParamSpec> specs = new ArrayList<>();
        for (ParamConfigPanel row : parameters)
        {
            specs.add(row.read());
        }
        return specs;
    }

    /**
     * Reads the call as entered.
     *
     * @return the method with its arguments
     * @throws ValueParseException if a row has no valid value
     */
    public CallArguments read() throws ValueParseException
    {
        ParamSpec object = readReceiver();
        Object[] values = readParameters().stream().map(ObjectFactory::valueOf).toArray();
        return new CallArguments(method, object == null ? null : ObjectFactory.valueOf(object), values);
    }
}
