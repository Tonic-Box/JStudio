package com.tonic.ui.live.heap;

import com.tonic.live.LiveSession;
import com.tonic.live.protocol.FieldPage;
import com.tonic.live.protocol.InstancePage;
import com.tonic.live.protocol.LiveField;
import com.tonic.live.protocol.LiveInstance;
import com.tonic.live.value.TypeNames;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MemberName;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.service.debug.ObjectReach;
import com.tonic.ui.live.AbstractLiveView;
import com.tonic.ui.live.LiveFieldTable;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JProgressBar;
import javax.swing.JSplitPane;
import javax.swing.ListSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.stream.Collectors;

/** The objects of a class in the attached JVM, with the fields of the selected one, which can be edited and followed to other objects. */
public final class LiveInstancesView extends AbstractLiveView
{

    private static final int MAX_INSTANCES = 10_000;
    private static final int MAX_VISITED = 3_000_000;
    private static final int ELEMENTS_AT_ONCE = 1_000;

    private final ClassEntryModel classEntry;
    private final JLabel status = new JLabel(" ");
    private final JProgressBar progress = new JProgressBar();
    private final JButton refreshButton = new JButton("Refresh", Icons.getIcon("refresh"));
    private final JCheckBox withSubclasses = new JCheckBox("Include subclasses", true);
    private final DefaultListModel<LiveInstance> instances = new DefaultListModel<>();
    private final JList<LiveInstance> instanceList = new JList<>(instances);
    private final LatestLoad instanceLoad = new LatestLoad();

    private final JButton backButton = new JButton(Icons.getIcon("back"));
    private final JLabel title = new JLabel(" ");
    private final JButton earlierButton = new JButton("Previous");
    private final JButton laterButton = new JButton("Next");
    private final LiveFieldTable<LiveField> fields = new LiveFieldTable<>(this::set, this::follow);
    private final LatestLoad fieldLoad = new LatestLoad();
    private final Deque<Shown> visited = new ArrayDeque<>();
    private Shown shown;

    /**
     * Builds the view for one class.
     *
     * @param classEntry the class whose instances are listed
     */
    public LiveInstancesView(ClassEntryModel classEntry)
    {
        super(new BorderLayout());
        this.classEntry = classEntry;

        refreshButton.setFocusable(false);
        refreshButton.setToolTipText("Walk the heap again");
        refreshButton.addActionListener(e -> reload());
        withSubclasses.setFocusable(false);
        withSubclasses.setOpaque(false);
        withSubclasses.addActionListener(e -> reload());
        progress.setIndeterminate(true);
        progress.setPreferredSize(new Dimension(90, 14));
        progress.setVisible(false);
        status.setForeground(JStudioTheme.getTextSecondary());
        ThemedJPanel topBar = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        topBar.add(refreshButton);
        topBar.add(withSubclasses);
        topBar.add(progress);
        topBar.add(status);
        add(topBar, BorderLayout.NORTH);

        instanceList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        instanceList.setCellRenderer(new InstanceRenderer());
        instanceList.addListSelectionListener(e ->
        {
            LiveInstance selected = instanceList.getSelectedValue();
            if (!e.getValueIsAdjusting() && selected != null)
            {
                visited.clear();
                show(new Shown(selected.getHandleId(), live.getNames().valueInProject(selected.getLabel()), 0));
            }
        });

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new ThemedJScrollPane(instanceList), buildDetailPanel());
        split.setDividerLocation(280);
        split.setBorder(BorderFactory.createEmptyBorder());
        add(split, BorderLayout.CENTER);
    }

    private Component buildDetailPanel()
    {
        backButton.setToolTipText("Back to the previous object");
        backButton.setFocusable(false);
        backButton.setEnabled(false);
        backButton.addActionListener(e -> show(visited.pop()));
        title.setForeground(JStudioTheme.getAccent());
        earlierButton.setFocusable(false);
        earlierButton.addActionListener(e -> show(shown.from(shown.firstElement - ELEMENTS_AT_ONCE)));
        laterButton.setFocusable(false);
        laterButton.addActionListener(e -> show(shown.from(shown.firstElement + ELEMENTS_AT_ONCE)));
        ThemedJPanel header = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        header.add(backButton);
        header.add(title);
        header.add(earlierButton);
        header.add(laterButton);
        showPaging(0);

        ThemedJPanel detail = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        detail.add(header, BorderLayout.NORTH);
        detail.add(new ThemedJScrollPane(fields), BorderLayout.CENTER);
        return detail;
    }

    @Override
    protected void readTarget()
    {
        LiveSession session = live.getSession();
        String classInJvm = live.getNames().toJvm().classAfter(classEntry.getClassName());
        boolean subclasses = withSubclasses.isSelected();
        clear();
        progress.setVisible(true);
        status.setText("Walking the heap...");
        instanceLoad.run(load -> ObjectReach.listInstances(session, classInJvm, subclasses, MAX_INSTANCES, MAX_VISITED), this::showInstances, failure ->
        {
            progress.setVisible(false);
            status.setText(Failures.describe(failure));
        });
    }

    private void clear()
    {
        instances.clear();
        visited.clear();
        shown = null;
        fieldLoad.cancel();
        fields.setRows(List.of());
        title.setText(" ");
        backButton.setEnabled(false);
        showPaging(0);
    }

    private void showInstances(InstancePage found)
    {
        progress.setVisible(false);
        instances.addAll(found.getInstances());
        String note = found.getEnd().getNote();
        status.setText(found.getInstances().size() + (found.getInstances().size() == 1 ? " object" : " objects") + (note.isEmpty() ? "" : " (" + note + ")"));
    }

    private void follow(LiveFieldTable.Row<LiveField> row)
    {
        visited.push(shown);
        show(new Shown(row.getSource().getRefHandleId(), row.getValue(), 0));
    }

    private void show(Shown object)
    {
        LiveSession session = live.getSession();
        shown = object;
        title.setText(object.label);
        backButton.setEnabled(!visited.isEmpty());
        fieldLoad.run(load -> session.instanceFields(object.handle, object.firstElement, ELEMENTS_AT_ONCE), this::showFields, failure ->
        {
            fields.setRows(List.of());
            title.setText(object.label + ": " + Failures.describe(failure));
        });
    }

    private void showFields(FieldPage page)
    {
        fields.setRows(page.getFields().stream().map(this::rowOf).collect(Collectors.toList()));
        showPaging(page.getTotal());
    }

    private void showPaging(int total)
    {
        boolean paged = total > ELEMENTS_AT_ONCE;
        earlierButton.setVisible(paged);
        laterButton.setVisible(paged);
        if (paged)
        {
            earlierButton.setEnabled(shown.firstElement > 0);
            laterButton.setEnabled(shown.firstElement + ELEMENTS_AT_ONCE < total);
            title.setText(shown.label + ", " + shown.firstElement + " to " + (Math.min(total, shown.firstElement + ELEMENTS_AT_ONCE) - 1) + " of " + total);
        }
    }

    private LiveFieldTable.Row<LiveField> rowOf(LiveField field)
    {
        MemberName inProject = live.getNames().toProject().memberAfter(new MemberName(field.getDeclaringClass().replace('.', '/'), field.getName(), field.getTypeDesc()));
        boolean isObject = field.getTypeDesc().startsWith("L") || field.getTypeDesc().startsWith("[");
        return new LiveFieldTable.Row<>(inProject.getName(), inProject.getDescriptor(), live.getNames().valueInProject(field.getDisplay()), field.isEditable(), field.isReference(), isObject && TypeNames.unboxed(field.getTypeDesc()) == null, field);
    }

    private void set(LiveFieldTable.Row<LiveField> row, String value)
    {
        LiveSession session = live.getSession();
        Shown object = shown;
        LiveField field = row.getSource();
        fieldLoad.run(load ->
        {
            session.setInstanceField(object.handle, field.getDeclaringClass(), field.getName(), field.getTypeDesc(), value);
            return session.instanceFields(object.handle, object.firstElement, ELEMENTS_AT_ONCE);
        }, this::showFields, failure -> status.setText(row.getName() + " is unchanged: " + Failures.describe(failure)));
    }

    /** An object the fields are shown of, with the first element of its page when it is an array. */
    private static final class Shown
    {
        private final long handle;
        private final String label;
        private final int firstElement;

        private Shown(long handle, String label, int firstElement)
        {
            this.handle = handle;
            this.label = label;
            this.firstElement = firstElement;
        }

        private Shown from(int element)
        {
            return new Shown(handle, label, element);
        }
    }

    private final class InstanceRenderer extends DefaultListCellRenderer
    {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            super.getListCellRendererComponent(list, live.getNames().valueInProject(((LiveInstance) value).getLabel()), index, isSelected, cellHasFocus);
            setFont(JStudioTheme.getCodeFont(12));
            setBorder(BorderFactory.createEmptyBorder(2, 8, 2, 8));
            return this;
        }
    }
}
