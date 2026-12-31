package com.tonic.ui.live.statics;

import com.tonic.live.LiveSession;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.StaticField;
import com.tonic.live.protocol.StaticMethod;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.ThemedJTextArea;
import com.tonic.ui.live.AbstractLiveView;
import com.tonic.ui.live.LiveFieldTable;
import com.tonic.ui.live.RemoteRuns;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The static fields of a class in the attached JVM, whose values can be edited, and its static methods, which can be called. */
public final class LiveStaticsView extends AbstractLiveView
{

    private static final int RESULT_ROWS = 6;

    private final ClassEntryModel classEntry;
    private final JLabel status = new JLabel(" ");
    private final JButton refreshButton = new JButton("Refresh", Icons.getIcon("refresh"));
    private final LiveFieldTable<StaticField> fields = new LiveFieldTable<>(this::set, row ->
    {
    });
    private final DefaultListModel<MethodRow> methods = new DefaultListModel<>();
    private final JList<MethodRow> methodList = new JList<>(methods);
    private final JButton invokeButton = new JButton("Invoke...", Icons.getIcon("run"));
    private final ThemedJTextArea results = new ThemedJTextArea(RESULT_ROWS, 0);
    private final RemoteRuns runs = new RemoteRuns(this::showResult);

    /**
     * Builds the view for one class.
     *
     * @param classEntry the class whose statics are shown
     */
    public LiveStaticsView(ClassEntryModel classEntry)
    {
        super(new BorderLayout());
        this.classEntry = classEntry;

        refreshButton.setFocusable(false);
        refreshButton.setToolTipText("Read the fields again");
        refreshButton.addActionListener(e -> reload());
        status.setForeground(JStudioTheme.getTextSecondary());
        ThemedJPanel topBar = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        topBar.add(refreshButton);
        topBar.add(status);
        add(topBar, BorderLayout.NORTH);

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, titled("Static Fields", new ThemedJScrollPane(fields)), buildMethodsPanel());
        split.setResizeWeight(0.5);
        split.setBorder(BorderFactory.createEmptyBorder());
        add(split, BorderLayout.CENTER);
    }

    private static ThemedJPanel titled(String title, Component content)
    {
        JLabel label = new JLabel(title);
        label.setForeground(JStudioTheme.getTextSecondary());
        label.setBorder(BorderFactory.createEmptyBorder(4, 8, 2, 8));
        ThemedJPanel panel = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        panel.add(label, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private Component buildMethodsPanel()
    {
        methodList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        methodList.setCellRenderer(new MethodRenderer());
        methodList.addListSelectionListener(e -> invokeButton.setEnabled(methodList.getSelectedValue() != null));

        invokeButton.setFocusable(false);
        invokeButton.setEnabled(false);
        invokeButton.addActionListener(e -> invoke(methodList.getSelectedValue()));
        ThemedJPanel buttons = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        buttons.add(invokeButton);
        buttons.add(runs.getStopButton());

        results.setEditable(false);
        ThemedJPanel south = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        south.add(buttons, BorderLayout.NORTH);
        south.add(new ThemedJScrollPane(results), BorderLayout.CENTER);

        ThemedJPanel panel = titled("Static Methods", new ThemedJScrollPane(methodList));
        panel.add(south, BorderLayout.SOUTH);
        return panel;
    }

    @Override
    protected void readTarget()
    {
        refreshButton.setEnabled(false);
        status.setText("Reading...");
        SwingWorkers.run(this::read, this::show, failure ->
        {
            refreshButton.setEnabled(true);
            status.setText(Failures.describe(failure));
        });
    }

    private Content read() throws IOException
    {
        LiveSession session = live.getSession();
        String classInJvm = classInJvm();
        Renames toProject = live.getNames().toProject();
        List<LiveFieldTable.Row<StaticField>> rows = session.getStatics(classInJvm).stream().map(field -> rowOf(field, toProject.memberAfter(new MemberName(classInJvm, field.getName(), field.getTypeDesc())), live.getNames().valueInProject(field.getValue()))).collect(Collectors.toList());
        List<MethodRow> found = session.listStaticMethods(classInJvm).stream().map(method -> new MethodRow(method, toProject.memberAfter(new MemberName(classInJvm, method.getName(), method.getDesc())))).collect(Collectors.toList());
        return new Content(rows, found);
    }

    private String classInJvm()
    {
        return live.getNames().toJvm().classAfter(classEntry.getClassName());
    }

    private static LiveFieldTable.Row<StaticField> rowOf(StaticField field, MemberName inProject, String value)
    {
        boolean editable = field.getKind() == LiveProtocol.STATIC_PRIMITIVE || field.getKind() == LiveProtocol.STATIC_STRING;
        boolean nullable = field.getKind() == LiveProtocol.STATIC_REFERENCE || field.getKind() == LiveProtocol.STATIC_STRING;
        return new LiveFieldTable.Row<>(inProject.getName(), inProject.getDescriptor(), value, editable, false, nullable, field);
    }

    private void show(Content content)
    {
        refreshButton.setEnabled(true);
        fields.setRows(content.fields);
        methods.clear();
        content.methods.forEach(methods::addElement);
        status.setText(content.fields.size() + " fields, " + content.methods.size() + " methods");
    }

    private void set(LiveFieldTable.Row<StaticField> row, String value)
    {
        LiveSession session = live.getSession();
        String classInJvm = classInJvm();
        StaticField field = row.getSource();
        SwingWorkers.run(() -> session.setStatic(classInJvm, field.getName(), field.getTypeDesc(), value), now -> readTarget(), failure ->
                status.setText(row.getName() + " is unchanged: " + Failures.describe(failure)));
    }

    private void invoke(MethodRow row)
    {
        List<String> types = DescriptorParser.parseParameterTypes(row.inProject.getDescriptor());
        JPanel form = new JPanel(new GridLayout(types.size(), 2, 6, 4));
        List<JTextField> inputs = new ArrayList<>();
        for (String type : types)
        {
            JTextField input = new JTextField(16);
            inputs.add(input);
            form.add(new JLabel(type + ":"));
            form.add(input);
        }
        if (!types.isEmpty() && JOptionPane.showConfirmDialog(this, form, "Invoke " + row.inProject.getName(), JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION)
        {
            return;
        }

        LiveSession session = live.getSession();
        String classInJvm = classInJvm();
        List<String> arguments = inputs.stream().map(JTextField::getText).collect(Collectors.toList());
        results.append(row + "\n");
        runs.start(() -> session.invokeStatic(classInJvm, row.method.getName(), row.method.getDesc(), arguments));
    }

    private void showResult(String text)
    {
        results.append(text + "\n");
        results.setCaretPosition(results.getDocument().getLength());
    }

    private static final class Content
    {
        private final List<LiveFieldTable.Row<StaticField>> fields;
        private final List<MethodRow> methods;

        private Content(List<LiveFieldTable.Row<StaticField>> fields, List<MethodRow> methods)
        {
            this.fields = fields;
            this.methods = methods;
        }
    }

    private static final class MethodRow
    {
        private final StaticMethod method;
        private final MemberName inProject;

        private MethodRow(StaticMethod method, MemberName inProject)
        {
            this.method = method;
            this.inProject = inProject;
        }

        @Override
        public String toString()
        {
            return inProject.getName() + "(" + DescriptorParser.formatMethodParams(inProject.getDescriptor()) + "): " + DescriptorParser.formatReturnType(inProject.getDescriptor());
        }
    }

    private static final class MethodRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            setFont(JStudioTheme.getCodeFont(12));
            setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
            return this;
        }
    }
}
