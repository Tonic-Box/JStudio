package com.tonic.service;

import com.tonic.model.ProjectDatabase;
import com.tonic.model.ProjectModel;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.service.history.SavedEdits;
import lombok.Getter;

import java.io.File;
import java.io.IOException;

/** A project that was read together with its history and is not the current one yet. */
@Getter
public final class OpenedProject
{

    private final ProjectModel project;
    private final LocalHistory history;
    private final ProjectDatabase database;

    /** The saved edits that were made on another version of the source file, to be applied or left, or null when there is nothing to decide. */
    private SavedEdits undecidedEdits;

    /** What the user has to know about how the project was read, or null when there is nothing to tell. */
    private String problem;

    private OpenedProject(ProjectModel project)
    {
        this.project = project;
        this.history = LocalHistoryService.getInstance().open(project);
        this.database = ProjectDatabaseService.databaseOf(project);
    }

    /**
     * Wraps a project that is not read from a file, such as a new one.
     *
     * @param project the project
     * @return the opened project
     */
    public static OpenedProject of(ProjectModel project)
    {
        return new OpenedProject(project);
    }

    /**
     * Reads a project and applies the edits saved for it, unless its source file changed since: those are left undecided. Edits that cannot be applied are left in the history.
     *
     * @param source the jar or zip, class file or directory
     * @param databaseFile the project file it is opened through, or null for the one beside the source
     * @param progress told about each entry read
     * @return the opened project
     * @throws IOException if the source cannot be read
     */
    public static OpenedProject read(File source, File databaseFile, ProjectService.ProgressCallback progress) throws IOException
    {
        ProjectModel project = ProjectService.getInstance().read(source, progress);
        project.setDatabaseFile(databaseFile);
        OpenedProject opened = new OpenedProject(project);
        ProjectLibraries.open(project, opened.database.getLibraries());
        opened.undecidedEdits = opened.history.savedEdits();
        if (opened.undecidedEdits != null && !opened.undecidedEdits.isSourceChanged())
        {
            opened.applyOrReport();
        }
        return opened;
    }

    private void applyOrReport()
    {
        try
        {
            applySavedEdits();
        }
        catch (IOException e)
        {
            undecidedEdits = null;
            problem = "The edits saved for " + project.getProjectName() + " could not be applied, so it is open as the file has it: " + e.getMessage() + "\nWhat can still be read of them stays in Local History.";
        }
    }

    /**
     * Applies the undecided edits, which makes the project what it was when they were saved.
     *
     * @throws IOException if they cannot be read back
     */
    public void applySavedEdits() throws IOException
    {
        SavedEdits edits = undecidedEdits;
        try
        {
            history.restore(edits.getSnapshot());
        }
        catch (IllegalStateException e)
        {
            throw new IOException(e.getMessage(), e);
        }
        project.takeChanges();
        project.setEdited(true);
        project.setDirty(edits.isSourceChanged());
        undecidedEdits = null;
    }

    /**
     * Leaves the undecided edits in the history and keeps the project as the source file has it, which is not asked again for that version of the file.
     *
     * @throws IOException if the decision cannot be stored
     */
    public void leaveSavedEdits() throws IOException
    {
        undecidedEdits = null;
        history.leaveSavedEdits();
    }

    /** Makes the project, its history and its comments and bookmarks the current ones and announces it. */
    public void makeCurrent()
    {
        LocalHistoryService.getInstance().follow(project, history);
        ProjectDatabaseService.getInstance().open(project, database);
        ProjectService.getInstance().makeCurrent(project);
    }
}
