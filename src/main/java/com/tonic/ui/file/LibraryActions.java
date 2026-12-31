package com.tonic.ui.file;

import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectLibraries;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.core.task.BackgroundTask;

import java.awt.Component;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Sets the libraries of the open project, in which classes are looked up that it does not have itself. */
public final class LibraryActions
{

    private LibraryActions()
    {
    }

    /**
     * Lists the libraries of the open project, those that were not found included.
     *
     * @return the jars and directories
     */
    public static List<File> current()
    {
        ProjectDatabaseService databases = ProjectDatabaseService.getInstance();
        return databases.hasDatabase() ? databases.getDatabase().getLibraries() : List.of();
    }

    /**
     * Asks for jars and directories and adds them to the libraries.
     *
     * @param parent the component to ask and report in
     * @param project the open project
     * @param then run on the event thread once the classes can be found, and not at all when nothing was added
     */
    public static void add(Component parent, ProjectModel project, Runnable then)
    {
        Set<File> libraries = new LinkedHashSet<>(current());
        FileDialogs.openSeveral(parent, "Add Libraries", true, "Jars", "jar").forEach(file -> libraries.add(file.getAbsoluteFile()));
        if (libraries.size() > current().size())
        {
            set(parent, project, new ArrayList<>(libraries), then);
        }
    }

    /**
     * Replaces the libraries.
     *
     * @param parent the component to report in
     * @param project the open project
     * @param libraries the jars and directories
     * @param then run on the event thread once the classes can be found, and not at all when a library cannot be read
     */
    public static void set(Component parent, ProjectModel project, List<File> libraries, Runnable then)
    {
        String label = "Setting the libraries";
        BackgroundTask.start(label, progress ->
        {
            ProjectEdits.setLibraries(parent, project, ProjectLibraries.existing(libraries));
            return null;
        }, done ->
        {
            if (project == ProjectService.getInstance().getCurrentProject())
            {
                ProjectDatabaseService.getInstance().setLibraries(libraries);
                then.run();
            }
        }, failure -> BackgroundEdit.showFailure(parent, label, failure));
    }
}
