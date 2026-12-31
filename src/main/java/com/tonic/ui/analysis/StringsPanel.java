package com.tonic.ui.analysis;

import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsSearch;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.SearchRun;
import com.tonic.ui.core.component.Showing;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.ColumnWidths;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.StringRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The strings tab: lists the string constants of every class of the project, collected anew when the tab is shown after a change. */
public class StringsPanel extends ThemedJPanel
{

    private static final int LIMIT = 1_000_000;
    private static final Comparator<StringEntry> BY_PLACE = Comparator.comparing((StringEntry entry) -> entry.className).thenComparing(entry -> entry.index);

    private final ProjectModel project;
    private final JTextField filterField = new JTextField(25);
    private final ResultsTable<StringEntry> table = new ResultsTable<>(List.of(ResultsColumn.text("String", ColumnWidths.STRING_VALUE, entry -> entry.value), ResultsColumn.text("Class", ColumnWidths.CLASS_NAME, entry -> entry.className)));
    private final ResultsSearch<StringEntry> search = new ResultsSearch<>(table, LIMIT, "classes", "strings", "");
    private long listedVersion;

    /**
     * Builds the filter bar, strings table and status line.
     *
     * @param project the project whose constant pools are listed
     */
    public StringsPanel(ProjectModel project)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.project = project;

        JButton refreshButton = new JButton("Refresh");
        refreshButton.addActionListener(e -> extractStrings());
        Typing.onTyped(filterField, this::applyFilter);
        table.onOpened(entry -> EventBus.getInstance().post(new ClassSelectedEvent(this, entry.classEntry)));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        toolbar.setOpaque(false);
        toolbar.add(new JLabel("Filter:"));
        toolbar.add(filterField);
        toolbar.add(refreshButton);
        add(toolbar, BorderLayout.NORTH);
        add(new ThemedJScrollPane(table), BorderLayout.CENTER);
        add(search, BorderLayout.SOUTH);
        Showing.onShown(this, () ->
        {
            if (listedVersion != project.getBytecodeVersion())
            {
                extractStrings();
            }
        });
    }

    /** Collects the strings of all classes anew. */
    public void extractStrings()
    {
        listedVersion = project.getBytecodeVersion();
        List<ClassEntryModel> classes = project.getUserClasses();
        search.start(classes.size(), BY_PLACE, run -> run.forEach(classes, entry -> collect(entry, run)));
    }

    private static void collect(ClassEntryModel entry, SearchRun<StringEntry> run)
    {
        ConstPool pool = entry.getClassFile().getConstPool();
        String className = entry.getClassName().replace('/', '.');
        List<Item<?>> items = pool.getItems();
        for (int i = 1; i < items.size(); i++)
        {
            if (items.get(i) instanceof StringRefItem)
            {
                Item<?> text = items.get(((StringRefItem) items.get(i)).getValue());
                if (text instanceof Utf8Item && !((Utf8Item) text).getValue().isEmpty())
                {
                    run.add(new StringEntry(((Utf8Item) text).getValue(), className, i, entry));
                }
            }
        }
    }

    private void applyFilter()
    {
        String wanted = filterField.getText().trim().toLowerCase(Locale.ROOT);
        table.setFilter(wanted.isEmpty() ? null : entry -> entry.value.toLowerCase(Locale.ROOT).contains(wanted) || entry.className.toLowerCase(Locale.ROOT).contains(wanted));
    }

    private static final class StringEntry
    {
        private final String value;
        private final String className;
        private final int index;
        private final ClassEntryModel classEntry;

        private StringEntry(String value, String className, int index, ClassEntryModel classEntry)
        {
            this.value = value;
            this.className = className;
            this.index = index;
            this.classEntry = classEntry;
        }
    }
}
