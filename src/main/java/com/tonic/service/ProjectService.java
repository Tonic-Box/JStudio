package com.tonic.service;

import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.yabr.parser.ClassPool;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The holder of the current project, which reads projects from files and directories. */
@Getter
public final class ProjectService
{

    private static final ProjectService INSTANCE = new ProjectService();

    /** The project that is open, or null. */
    private volatile ProjectModel currentProject;

    private ProjectService()
    {
    }

    /** @return the shared instance */
    public static ProjectService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Makes a new empty project the current one without announcing it.
     *
     * @param name the project name
     * @return the project
     */
    public ProjectModel createProject(String name)
    {
        replaceCurrent(newProject(name));
        return currentProject;
    }

    /**
     * Makes an empty project that is not the current one.
     *
     * @param name the project name
     * @return the project
     */
    public ProjectModel newProject(String name)
    {
        ProjectModel project = new ProjectModel();
        project.setProjectName(name);
        project.setClassPool(new ClassPool());
        return project;
    }

    /**
     * Reads a jar or zip, a class file, or the class files under a directory into a project that is not the current one, logging entries that cannot be read.
     *
     * @param source the file or directory
     * @param progress told about each entry
     * @return the project
     * @throws IOException if the source does not exist, is of another kind or cannot be read
     */
    public ProjectModel read(File source, ProgressCallback progress) throws IOException
    {
        return ProjectReader.read(source, progress).toProject(source);
    }

    /**
     * Reads a jar or zip, a class file, or the class files under a directory and makes it the current project.
     *
     * @param source the file or directory
     * @param progress told about each entry
     * @return the project
     * @throws IOException if the source does not exist, is of another kind or cannot be read
     */
    public ProjectModel load(File source, ProgressCallback progress) throws IOException
    {
        return makeCurrent(read(source, progress));
    }

    /**
     * Adds the classes and resources of files and directories to a project as one edit, in place of those of the same names.
     *
     * @param project the project
     * @param sources the files and directories
     * @param progress told about each entry
     * @return how many classes were read
     * @throws IOException if a source cannot be read, in which case nothing is added
     */
    public int append(ProjectModel project, List<File> sources, ProgressCallback progress) throws IOException
    {
        List<ProjectReader> read = new ArrayList<>();
        for (File source : sources)
        {
            read.add(ProjectReader.read(source, progress));
        }
        String label = sources.size() == 1 ? "Append " + sources.get(0).getName() : "Append " + sources.size() + " files";
        return ProjectEdits.apply(this, project, label, Snapshot.Trigger.APPEND, edited ->
        {
            read.forEach(contents -> contents.addTo(edited));
            return read.stream().mapToInt(contents -> contents.getClasses().size()).sum();
        });
    }

    /**
     * Makes a project the current one and announces it.
     *
     * @param project the project, typically from {@code read}
     * @return the project
     */
    public ProjectModel makeCurrent(ProjectModel project)
    {
        replaceCurrent(project);
        int resources = project.getResourceCount();
        String message = "Loaded " + project.getClassCount() + " classes" + (resources > 0 ? ", " + resources + " resources" : "") + " from " + project.getProjectName();
        EventBus.getInstance().post(new StatusMessageEvent(this, message));
        EventBus.getInstance().post(new ProjectLoadedEvent(this, project));
        return project;
    }

    private void replaceCurrent(ProjectModel project)
    {
        ProjectModel previous = currentProject;
        currentProject = project;
        if (previous != null && previous != project)
        {
            try
            {
                previous.releaseLibraries();
            }
            catch (IOException e)
            {
                ConsoleLogService.getInstance().error("A library of " + previous.getProjectName() + " could not be closed: " + e.getMessage());
            }
        }
    }

    /** Clears and drops the current project; safe to call when none is open. */
    public void closeProject()
    {
        ProjectModel closed = currentProject;
        replaceCurrent(null);
        if (closed != null)
        {
            closed.clear();
        }
    }

    /**
     * Reports whether a project with at least one class is open.
     *
     * @return true if such a project is open
     */
    public boolean hasProject()
    {
        ProjectModel project = currentProject;
        return project != null && project.getClassCount() > 0;
    }

    /** A receiver for progress, item by item. */
    @FunctionalInterface
    public interface ProgressCallback
    {
        /** Ignores all progress. */
        ProgressCallback NONE = (current, total, message) ->
        {
        };

        /**
         * Reports progress after one item.
         *
         * @param current how many items are done
         * @param total how many items there are
         * @param message what was just processed
         */
        void onProgress(int current, int total, String message);

        /**
         * Tells whether the work is no longer wanted, for work that takes long between two reports.
         *
         * @return true once it was cancelled
         */
        default boolean isCancelled()
        {
            return false;
        }
    }
}
