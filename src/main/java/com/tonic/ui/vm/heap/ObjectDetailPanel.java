package com.tonic.ui.vm.heap;

import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.heap.model.HeapObject;
import com.tonic.service.vm.heap.model.HeapWrite;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.type.AccessFlags;
import java.awt.BorderLayout;
import java.awt.Font;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;

/** Shows one recorded object: what it holds at the end of the run, where it was allocated and what was written to it. */
public class ObjectDetailPanel extends ThemedJPanel
{

    private static final int MOST_LINES = 1_000;
    private static final int LONGEST_VALUE = 500;

    private final JLabel header = new JLabel();
    private final JTextArea contents = createArea();
    private final JTextArea location = createArea();
    private final JTextArea writes = createArea();
    private VmInstance machine;

    /** Creates the panel showing no object. */
    public ObjectDetailPanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        header.setFont(header.getFont().deriveFont(Font.BOLD, UIConstants.FONT_SIZE_LARGE));
        header.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        add(header, BorderLayout.NORTH);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Contents", new JScrollPane(contents));
        tabs.addTab("Allocated in", new JScrollPane(location));
        tabs.addTab("Writes", new JScrollPane(writes));
        add(tabs, BorderLayout.CENTER);
        setObject(null);
    }

    private static JTextArea createArea()
    {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));
        return area;
    }

    /**
     * Sets the VM the objects belong to.
     *
     * @param machine the VM of the recorded run, or null for none
     */
    void setMachine(VmInstance machine)
    {
        this.machine = machine;
    }

    /**
     * Shows an object.
     *
     * @param object the object, or null for none
     */
    void setObject(HeapObject object)
    {
        header.setText(object == null ? "No object selected" : HeapObject.simpleName(object.getClassName()) + " #" + object.getId());
        show(contents, object == null ? List.of() : describeContents(object));
        show(location, object == null ? List.of() : object.getLocation() == null ? List.of("Not recorded") : object.getLocation().getFrames().stream().map(Object::toString).collect(Collectors.toList()));
        show(writes, object == null ? List.of() : describeWrites(object.getWrites()));
    }

    private static void show(JTextArea area, List<String> lines)
    {
        area.setText(String.join("\n", lines));
        area.setCaretPosition(0);
    }

    private List<String> describeContents(HeapObject object)
    {
        ObjectInstance instance = object.getInstance();
        if (instance instanceof ArrayInstance)
        {
            return describeElements((ArrayInstance) instance);
        }
        List<String> lines = new ArrayList<>();
        if (object.getClassName().equals("java/lang/String"))
        {
            lines.add(describe(instance));
        }
        for (ClassFile type = machine.getClassPool().get(object.getClassName()); type != null; type = type.getSuperClassName() == null ? null : machine.getClassPool().get(type.getSuperClassName()))
        {
            for (FieldEntry field : type.getFields())
            {
                if ((field.getAccess() & AccessFlags.ACC_STATIC) == 0)
                {
                    lines.add(DescriptorParser.formatFieldDescriptor(field.getDesc()) + " " + field.getName() + " = " + describe(instance.getField(field.getOwnerName(), field.getName(), field.getDesc())));
                }
            }
        }
        return lines.isEmpty() ? describeLastWrites(object.getWrites()) : lines;
    }

    /** The VM makes some classes, such as those of lambdas, itself, and their fields are only known from the writes. */
    private List<String> describeLastWrites(List<HeapWrite> written)
    {
        Map<String, String> values = new LinkedHashMap<>();
        written.forEach(write -> values.put(write.getTarget(), describe(write.getNewValue())));
        return values.isEmpty() ? List.of("No fields") : values.entrySet().stream().map(field -> field.getKey() + " = " + field.getValue()).collect(Collectors.toList());
    }

    private List<String> describeElements(ArrayInstance array)
    {
        List<String> lines = new ArrayList<>();
        lines.add(array.getLength() + " elements");
        for (int i = 0; i < Math.min(array.getLength(), MOST_LINES); i++)
        {
            lines.add("[" + i + "] = " + describe(array.get(i)));
        }
        addRest(lines, array.getLength());
        return lines;
    }

    private List<String> describeWrites(List<HeapWrite> written)
    {
        if (written.isEmpty())
        {
            return List.of("None recorded");
        }
        List<String> lines = new ArrayList<>();
        for (HeapWrite write : written.subList(0, Math.min(written.size(), MOST_LINES)))
        {
            String place = write.getLocation() == null ? "" : " in " + write.getLocation().getMethod();
            lines.add(write.getTarget() + ": " + describe(write.getOldValue()) + " -> " + describe(write.getNewValue()) + "  (instruction " + write.getInstruction() + place + ")");
        }
        addRest(lines, written.size());
        return lines;
    }

    private static void addRest(List<String> lines, int count)
    {
        if (count > MOST_LINES)
        {
            lines.add("... and " + (count - MOST_LINES) + " more");
        }
    }

    private String describe(Object value)
    {
        String text = machine.describe(value);
        String cut = text.length() > LONGEST_VALUE ? text.substring(0, LONGEST_VALUE) + "..." : text;
        return value instanceof ObjectInstance ? cut + " #" + ((ObjectInstance) value).getIdentityHashCode() : cut;
    }
}
