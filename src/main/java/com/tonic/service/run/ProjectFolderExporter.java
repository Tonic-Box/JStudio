package com.tonic.service.run;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.util.Failures;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Writes a project's current classes as class files, laid out by package in a folder. */
public final class ProjectFolderExporter
{

    private ProjectFolderExporter()
    {
    }

    /**
     * Writes the project's user classes. A class that cannot be written does not stop the others.
     *
     * @param project the project
     * @param folder the folder, created if missing
     * @param progress told about each class
     * @return why classes could not be written, by internal class name
     */
    public static Map<String, String> export(ProjectModel project, File folder, ProjectService.ProgressCallback progress)
    {
        List<ClassEntryModel> classes = project.getUserClasses();
        ExportFolder target = new ExportFolder(folder);
        Map<String, String> failures = new LinkedHashMap<>();
        int done = 0;
        for (ClassEntryModel entry : classes)
        {
            try
            {
                target.write(entry.getClassName(), ".class", entry.getClassFile().write());
            }
            catch (IOException | RuntimeException e)
            {
                failures.put(entry.getClassName(), Failures.describe(e));
            }
            progress.onProgress(++done, classes.size(), "Exporting " + entry.getSimpleName());
        }
        return failures;
    }
}
