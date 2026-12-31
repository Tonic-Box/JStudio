package com.tonic.ui.editor;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** What a project consists of, in numbers. */
@Getter
@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class ProjectSummary
{

    private String name = "No project loaded";
    private int classes;
    private int interfaces;
    private int methods;
    private int fields;

    /** The packages that have classes. */
    private final Set<String> packages = new HashSet<>();

    /** The number of classes by the major version of their class file. */
    private final Map<Integer, Integer> versions = new TreeMap<>();

    /** The classes that can be run, by name. */
    private final List<ClassEntryModel> mainClasses = new ArrayList<>();

    /**
     * Counts what a project has.
     *
     * @param project the project, or null for none
     * @return the numbers
     */
    static ProjectSummary of(ProjectModel project)
    {
        ProjectSummary summary = new ProjectSummary();
        if (project != null)
        {
            summary.name = project.getProjectName();
            project.getAllClasses().forEach(summary::add);
            summary.mainClasses.sort(Comparator.comparing(ClassEntryModel::getClassName));
        }
        return summary;
    }

    private void add(ClassEntryModel entry)
    {
        if (entry.isInterface())
        {
            interfaces++;
        }
        else
        {
            classes++;
        }
        methods += entry.getMethods().size();
        fields += entry.getFields().size();
        packages.add(entry.getPackageName());
        versions.merge(entry.getClassFile().getMajorVersion(), 1, Integer::sum);
        if (entry.hasMainMethod())
        {
            mainClasses.add(entry);
        }
    }
}
