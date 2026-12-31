package com.tonic.ui.dialog;

import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.model.ProjectModel;
import com.tonic.service.ClassSources;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsSearch;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.SearchRun;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.constants.ColumnWidths;
import com.tonic.ui.core.constants.UIConstants;

import javax.swing.JDialog;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Frame;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/** Non-modal dialog that searches the decompiled source of every project class by plain text, whole word or regex, and opens a match on double-click. */
public class FindInFilesDialog extends JDialog
{

    private static final int MATCH_LIMIT = 50_000;
    private static final int EXCERPT_LENGTH = 300;
    private static final Comparator<SearchMatch> BY_PLACE = Comparator.comparing((SearchMatch match) -> match.className).thenComparing(match -> match.lineNumber);

    private final ProjectModel project;
    private final JTextField searchField = new JTextField(30);
    private final JCheckBox caseSensitiveBox = new JCheckBox("Case sensitive");
    private final JCheckBox wholeWordBox = new JCheckBox("Whole word");
    private final JCheckBox regexBox = new JCheckBox("Regex");
    private final ResultsTable<SearchMatch> table = new ResultsTable<>(List.of(ResultsColumn.text("Class", ColumnWidths.CLASS_NAME, match -> match.className), ResultsColumn.number("Line", 50, match -> match.lineNumber), ResultsColumn.text("Match", ColumnWidths.STRING_VALUE, match -> match.lineText)));
    private final ResultsSearch<SearchMatch> search = new ResultsSearch<>(table, MATCH_LIMIT, "classes", "matches", "Enter search text and click Search.");

    /**
     * Creates the non-modal dialog.
     *
     * @param owner the owning window
     * @param project the project whose sources are searched
     */
    public FindInFilesDialog(Frame owner, ProjectModel project)
    {
        super(owner, "Find in Project", false);
        this.project = project;

        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(e -> search());
        searchField.addActionListener(e -> search());
        table.onOpened(match -> EventBus.getInstance().post(new ClassSelectedEvent(this, match.classEntry, match.lineNumber)));

        ThemedJPanel content = new ThemedJPanel(ThemedJPanel.BackgroundStyle.SECONDARY, new BorderLayout());
        JPanel controls = new JPanel(new BorderLayout());
        controls.setOpaque(false);
        controls.add(row(new JLabel("Search:"), searchField, searchButton), BorderLayout.NORTH);
        controls.add(row(caseSensitiveBox, wholeWordBox, regexBox), BorderLayout.SOUTH);
        content.add(controls, BorderLayout.NORTH);
        content.add(new ThemedJScrollPane(table), BorderLayout.CENTER);
        content.add(search, BorderLayout.SOUTH);
        setContentPane(content);

        setSize(700, 500);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    }

    private static JPanel row(JComponent... controls)
    {
        JPanel row = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        row.setOpaque(false);
        for (JComponent control : controls)
        {
            row.add(control);
        }
        return row;
    }

    private void search()
    {
        if (searchField.getText().isEmpty())
        {
            search.tell("Enter search text.");
            return;
        }
        try
        {
            Pattern pattern = buildPattern(searchField.getText());
            search.start(project.getAllClasses().size(), BY_PLACE, run -> find(pattern, run));
        }
        catch (PatternSyntaxException e)
        {
            search.tell("Invalid regex: " + e.getDescription());
        }
    }

    private void find(Pattern pattern, SearchRun<SearchMatch> run)
    {
        Map<Integer, List<ClassEntryModel>> byDepth = project.getAllClasses().stream().collect(Collectors.groupingBy(project::nestingDepthOf, TreeMap::new, Collectors.toList()));
        Set<String> shownInAnother = ConcurrentHashMap.newKeySet();
        for (List<ClassEntryModel> classes : byDepth.values())
        {
            run.forEach(classes, entry ->
            {
                if (!shownInAnother.contains(entry.getClassName()))
                {
                    find(pattern, entry, shownInAnother, run);
                }
            });
        }
    }

    private static void find(Pattern pattern, ClassEntryModel entry, Set<String> shownInAnother, SearchRun<SearchMatch> run)
    {
        ClassSource source = ClassSources.of(entry, run::isStopped);
        shownInAnother.addAll(source.getLines().getNestedClassNames());
        String[] lines = source.getText().split("\n");
        for (int i = 0; i < lines.length; i++)
        {
            Matcher matcher = pattern.matcher(lines[i]);
            if (matcher.find())
            {
                run.add(new SearchMatch(entry, i + 1, excerpt(lines[i], matcher.start())));
            }
        }
    }

    private static String excerpt(String line, int match)
    {
        int from = line.length() <= EXCERPT_LENGTH ? 0 : Math.max(0, match - EXCERPT_LENGTH / 2);
        int to = Math.min(line.length(), from + EXCERPT_LENGTH);
        return (from > 0 ? "..." : "") + line.substring(from, to).trim() + (to < line.length() ? "..." : "");
    }

    private Pattern buildPattern(String searchText)
    {
        String patternText = searchText;

        if (!regexBox.isSelected())
        {
            patternText = Pattern.quote(patternText);
        }

        if (wholeWordBox.isSelected())
        {
            patternText = "\\b" + patternText + "\\b";
        }

        int flags = caseSensitiveBox.isSelected() ? 0 : Pattern.CASE_INSENSITIVE;
        return Pattern.compile(patternText, flags);
    }

    /** Shows the dialog and focuses the search field. */
    public void showDialog()
    {
        searchField.requestFocus();
        setVisible(true);
    }

    /**
     * Shows the dialog with the search field filled and selected.
     *
     * @param searchText the initial search text
     */
    public void showDialog(String searchText)
    {
        searchField.setText(searchText);
        searchField.selectAll();
        showDialog();
    }

    private static final class SearchMatch
    {
        private final ClassEntryModel classEntry;
        private final String className;
        private final int lineNumber;
        private final String lineText;

        private SearchMatch(ClassEntryModel classEntry, int lineNumber, String lineText)
        {
            this.classEntry = classEntry;
            this.className = classEntry.getClassName().replace('/', '.');
            this.lineNumber = lineNumber;
            this.lineText = lineText;
        }
    }
}
