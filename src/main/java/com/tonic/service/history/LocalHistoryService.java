package com.tonic.service.history;

import com.tonic.model.ProjectModel;

import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import lombok.Getter;

/** The holder of the open project's local history, and of the listeners to be told when it changes. */
public final class LocalHistoryService
{

    private static final LocalHistoryService INSTANCE = new LocalHistoryService();

    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private volatile ProjectModel project;
    /**
     * -- GETTER --
     *  The open project's history.
     *
     * @return the history, or null when no project is open
     */
    @Getter
    private volatile LocalHistory current;

    private LocalHistoryService()
    {
    }

    /** @return the shared instance */
    public static LocalHistoryService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Reads a project's history without making it the current one.
     *
     * @param opened the project
     * @return its history
     */
    public LocalHistory open(ProjectModel opened)
    {
        return LocalHistory.open(opened, this::notifyListeners);
    }

    /**
     * Makes a project's history the current one.
     *
     * @param followed the project
     * @param history its history
     */
    public void follow(ProjectModel followed, LocalHistory history)
    {
        project = followed;
        current = history;
        SwingUtilities.invokeLater(this::notifyListeners);
    }

    /** Drops the current history with what was not saved of it; safe to call when there is none. */
    public void detach()
    {
        follow(null, null);
    }

    /**
     * A project's history, if it is the current one.
     *
     * @param candidate the project
     * @return the history, or null when that of another project or none is current
     */
    public LocalHistory historyOf(ProjectModel candidate)
    {
        return candidate == project ? current : null;
    }

    /**
     * Registers a listener run on the event dispatch thread whenever the snapshots or the current history change, ignoring one already registered.
     *
     * @param listener the listener
     */
    public void addListener(Runnable listener)
    {
        if (!listeners.contains(listener))
        {
            listeners.add(listener);
        }
    }

    /**
     * Unregisters a listener.
     *
     * @param listener the listener
     */
    public void removeListener(Runnable listener)
    {
        listeners.remove(listener);
    }

    /**
     * Counts the registered listeners, for tests that check for listener leaks.
     *
     * @return the number of listeners
     */
    public int getListenerCount()
    {
        return listeners.size();
    }

    private void notifyListeners()
    {
        listeners.forEach(Runnable::run);
    }
}
