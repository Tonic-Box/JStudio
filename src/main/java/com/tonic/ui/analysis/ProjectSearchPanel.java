package com.tonic.ui.analysis;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.core.component.ResultsColumn;
import com.tonic.ui.core.component.ResultsSearch;
import com.tonic.ui.core.component.ResultsTable;
import com.tonic.ui.core.component.SearchRun;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.constants.ColumnWidths;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.yabr.analysis.pattern.PatternMatcher;
import com.tonic.yabr.analysis.pattern.PatternSearch;
import com.tonic.yabr.analysis.pattern.SearchResult;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** The bytecode search tab: finds method calls, field accesses, allocations, casts and similar patterns across the project. */
public class ProjectSearchPanel extends ThemedJPanel
{

    private static final int LIMIT = 50_000;
    private static final Comparator<Match> BY_PLACE = Comparator.comparing((Match match) -> match.className).thenComparing(match -> match.method.getName()).thenComparing(match -> match.method.getDescriptor()).thenComparing(match -> match.offset);

    private final ProjectModel project;
    private final JComboBox<BytecodePattern> patternBox = new JComboBox<>(BytecodePattern.values());
    private final JTextField textField = new JTextField(30);
    private final ResultsTable<Match> table = new ResultsTable<>(List.of(ResultsColumn.text("Class", ColumnWidths.CLASS_NAME, match -> match.className), ResultsColumn.text("Method", ColumnWidths.METHOD_NAME, match -> match.method.getName()), ResultsColumn.text("Match", ColumnWidths.STRING_VALUE, match -> match.description)));
    private final ResultsSearch<Match> search = new ResultsSearch<>(table, LIMIT, "methods", "matches", "Enter part of a class or member name, or nothing to find all, and click Search.");

    /**
     * Builds the search controls and results table.
     *
     * @param project the project to search
     */
    public ProjectSearchPanel(ProjectModel project)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.project = project;

        JButton searchButton = new JButton("Search");
        searchButton.addActionListener(e -> search());
        textField.addActionListener(e -> search());
        patternBox.addActionListener(e -> textField.setEnabled(getPattern().hasTarget()));
        table.onOpened(match -> MethodLink.open(this, project, match.method.getOwner().getClassName(), match.method.getName(), match.method.getDescriptor()));

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        toolbar.setOpaque(false);
        toolbar.add(new JLabel("Search:"));
        toolbar.add(patternBox);
        toolbar.add(new JLabel("Containing:"));
        toolbar.add(textField);
        toolbar.add(searchButton);
        add(toolbar, BorderLayout.NORTH);
        add(new ThemedJScrollPane(table), BorderLayout.CENTER);
        add(search, BorderLayout.SOUTH);
    }

    private BytecodePattern getPattern()
    {
        return (BytecodePattern) patternBox.getSelectedItem();
    }

    private void search()
    {
        PatternMatcher matcher = getPattern().containing(textField.getText().trim());
        List<List<MethodEntryModel>> methods = project.getUserClasses().stream().map(ClassEntryModel::getMethods).collect(Collectors.toList());
        search.start(methods.stream().mapToInt(List::size).sum(), BY_PLACE, run -> run.forEachIn(methods, method -> find(method, matcher, run)));
    }

    private void find(MethodEntryModel method, PatternMatcher matcher, SearchRun<Match> run)
    {
        for (SearchResult result : new PatternSearch(project.getClassPool()).inMethod(method.getMethodEntry()).findPattern(matcher))
        {
            run.add(new Match(method, result));
        }
    }

    private static final class Match
    {
        private final MethodEntryModel method;
        private final String className;
        private final String description;
        private final int offset;

        private Match(MethodEntryModel method, SearchResult result)
        {
            this.method = method;
            this.className = method.getOwner().getClassName().replace('/', '.');
            this.description = result.getDescription();
            this.offset = result.getBytecodeOffset();
        }
    }
}
