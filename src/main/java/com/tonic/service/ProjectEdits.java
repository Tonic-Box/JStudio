package com.tonic.service;

import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectChangedEvent;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.history.HistoryDifference;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.yabr.parser.ClassFile;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;

/** The one way classes and resources of a project are edited: every edit is preceded by a local history snapshot, marks the project unsaved and is announced. */
public final class ProjectEdits
{

    private ProjectEdits()
    {
    }

    /**
     * Runs an edit while no other edit of the project runs. An edit made inside another one is part of it. When an edit fails, what it had changed by then is announced before the failure is passed on.
     *
     * @param <T> the edit's result type
     * @param <E> the exception the edit throws
     * @param source the poster of the change event
     * @param project the project to edit
     * @param label the name of the history snapshot holding the state before the edit
     * @param trigger what the edit is
     * @param edit the edit
     * @return the edit's result
     * @throws E if the edit throws it
     */
    public static <T, E extends Exception> T apply(Object source, ProjectModel project, String label, Snapshot.Trigger trigger, Edit<T, E> edit) throws E
    {
        ReentrantLock lock = project.getEditLock();
        lock.lock();
        try
        {
            if (lock.getHoldCount() > 1)
            {
                return edit.apply(project);
            }

            LocalHistory history = LocalHistoryService.getInstance().historyOf(project);
            Snapshot before = history == null ? null : history.snapshot(label, trigger);
            try
            {
                return edit.apply(project);
            }
            finally
            {
                if (!publish(source, project) && before != null)
                {
                    history.takeBack(before);
                }
            }
        }
        finally
        {
            lock.unlock();
        }
    }

    /**
     * Keeps the current project as it is under a name of the user's in its local history.
     *
     * @param project the current project
     * @param label the name
     * @return the snapshot, or null when nothing changed since the last checkpoint
     */
    public static Snapshot checkpoint(ProjectModel project, String label)
    {
        return betweenEdits(project, history -> history.snapshot(label, Snapshot.Trigger.MANUAL));
    }

    /**
     * Compares the current project with a snapshot of it.
     *
     * @param project the current project
     * @param snapshot the snapshot
     * @return the differences
     */
    public static HistoryDifference differenceFrom(ProjectModel project, Snapshot snapshot)
    {
        return betweenEdits(project, history -> history.differenceFrom(snapshot));
    }

    private static <T> T betweenEdits(ProjectModel project, Function<LocalHistory, T> reading)
    {
        project.getEditLock().lock();
        try
        {
            return reading.apply(LocalHistoryService.getInstance().historyOf(project));
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }

    private static boolean publish(Object source, ProjectModel project)
    {
        ProjectChange change = project.takeChanges();
        if (change.isEmpty())
        {
            return false;
        }
        project.setDirty(true);
        project.setEdited(true);
        EventBus.getInstance().post(new ProjectChangedEvent(source, project, change));
        return true;
    }

    /**
     * Adds classes that came from a running program. That is no edit of the user, so nothing is snapshotted or marked unsaved.
     *
     * @param source the poster of the change event
     * @param project the project to add to
     * @param arrivals the classes
     */
    public static void addArrivals(Object source, ProjectModel project, List<ClassFile> arrivals)
    {
        project.getEditLock().lock();
        try
        {
            arrivals.forEach(project::addClass);
            ProjectChange change = project.takeChanges();
            if (!change.isEmpty())
            {
                EventBus.getInstance().post(new ProjectChangedEvent(source, project, change));
            }
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }

    /**
     * Sets where classes are looked up that a project does not have itself. That is no edit of its classes, so nothing is snapshotted or marked unsaved.
     *
     * @param source the poster of the change event
     * @param project the project
     * @param libraries the jars and directories, in place of those set before
     * @throws IOException if one cannot be read, in which case nothing changes
     */
    public static void setLibraries(Object source, ProjectModel project, List<File> libraries) throws IOException
    {
        project.getEditLock().lock();
        try
        {
            project.setLibraries(libraries);
            EventBus.getInstance().post(new ProjectChangedEvent(source, project, project.takeChanges()));
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }

    /** A change to a project. */
    @FunctionalInterface
    public interface Edit<T, E extends Exception>
    {
        /**
         * Changes the project.
         *
         * @param project the project
         * @return the edit's result
         * @throws E if the edit fails
         */
        T apply(ProjectModel project) throws E;
    }
}
