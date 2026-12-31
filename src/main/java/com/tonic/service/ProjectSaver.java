package com.tonic.service;

import com.tonic.model.ProjectModel;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.service.run.ProjectJarExporter;

import java.io.File;
import java.io.IOException;

/** Saves the edits of the current project. */
public final class ProjectSaver
{

    private ProjectSaver()
    {
    }

    /**
     * Stores the edits of the current project beside its source file, from where they are applied when it is next opened.
     *
     * @param project the current project, which has a source file
     * @throws IOException if they cannot be stored, in which case the project stays unsaved
     */
    public static void saveEdits(ProjectModel project) throws IOException
    {
        project.getEditLock().lock();
        try
        {
            LocalHistory history = LocalHistoryService.getInstance().historyOf(project);
            if (history == null)
            {
                throw new IOException(project.getProjectName() + " is not open any more");
            }
            history.save();
            project.setDirty(false);
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }

    /**
     * Writes a project that has no source file to a jar, which becomes its source file.
     *
     * @param project the project
     * @param jar the jar to create or replace
     * @throws IOException if the jar cannot be written
     */
    public static void saveAsSource(ProjectModel project, File jar) throws IOException
    {
        project.getEditLock().lock();
        try
        {
            ProjectJarExporter.export(project, jar);
            project.setSourceFingerprint(ProjectReader.read(jar, ProjectService.ProgressCallback.NONE).fingerprint());
            project.setSourceFile(jar);
            project.setProjectName(jar.getName());
            project.forgetRenames();
            project.setEdited(false);
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }
}
