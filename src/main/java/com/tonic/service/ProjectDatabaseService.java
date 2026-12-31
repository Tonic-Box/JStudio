package com.tonic.service;

import com.tonic.event.EventBus;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.model.Bookmark;
import com.tonic.model.Comment;
import com.tonic.model.ProjectDatabase;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/** The holder of the open project database (comments, bookmarks, libraries), its save file and its dirty state. */
public class ProjectDatabaseService
{

    private static final ProjectDatabaseService INSTANCE = new ProjectDatabaseService();

    private ProjectDatabase currentDatabase;
    @Getter
    private File projectFile;
    @Getter
    private boolean dirty;
    private final List<DatabaseChangeListener> listeners = new ArrayList<>();

    private ProjectDatabaseService()
    {
    }

    /** @return the shared instance */
    public static ProjectDatabaseService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Reads a project's database: the one in the project file it was opened through or that is saved beside its source file, else a new one. A file that cannot be read is set aside rather than overwritten.
     *
     * @param project the project
     * @return the database
     */
    static ProjectDatabase databaseOf(ProjectModel project)
    {
        File file = fileOf(project);
        return file != null && file.exists() ? readOrSetAside(file) : new ProjectDatabase();
    }

    private static File fileOf(ProjectModel project)
    {
        return project.getDatabaseFile() != null ? project.getDatabaseFile() : defaultFileOf(project);
    }

    /**
     * Makes a project's database the current one.
     *
     * @param project the project
     * @param database its database, whose comments and bookmarks are brought to the names the project has now
     */
    void open(ProjectModel project, ProjectDatabase database)
    {
        projectFile = fileOf(project);
        currentDatabase = database;
        database.follow(database.getRenames().reversed().then(project.getRenames()), project.getRenames());
        aimAt(project);
        dirty = false;
        notifyListeners();
    }

    private static File defaultFileOf(ProjectModel project)
    {
        return project.getSourceFile() == null ? null : ProjectDatabase.getDefaultProjectFile(project.getSourceFile().getAbsoluteFile());
    }

    private static ProjectDatabase readOrSetAside(File file)
    {
        try
        {
            return ProjectDatabaseFile.read(file);
        }
        catch (IOException e)
        {
            ConsoleLogService.getInstance().error("The comments and bookmarks of this project cannot be read: " + e.getMessage());
            setAside(file);
            return new ProjectDatabase();
        }
    }

    private static void setAside(File file)
    {
        File aside = new File(file.getPath() + ".unreadable");
        try
        {
            Files.move(file.toPath(), aside.toPath(), StandardCopyOption.REPLACE_EXISTING);
            ConsoleLogService.getInstance().error(file.getName() + " was renamed to " + aside.getName() + " and a new project file is started.");
        }
        catch (IOException e)
        {
            ConsoleLogService.getInstance().error(file.getName() + " could not be renamed: " + e.getMessage());
        }
    }

    private void aimAt(ProjectModel project)
    {
        if (project.getSourceFile() != null)
        {
            currentDatabase.setTargetPath(project.getSourceFile().getAbsolutePath());
            currentDatabase.setTargetHash(project.getSourceFingerprint());
        }
    }

    /**
     * Points the current database at the source file a project was given after it was opened, to be saved beside that file from now on.
     *
     * @param project the project
     */
    public void followSourceFile(ProjectModel project)
    {
        projectFile = defaultFileOf(project);
        currentDatabase.setRenames(project.getRenames());
        aimAt(project);
        notifyListeners();
    }

    /**
     * Moves the comments and bookmarks along with what was renamed in the current project; does nothing when no database is open.
     *
     * @param project the current project
     * @param since what was renamed
     */
    public void follow(ProjectModel project, Renames since)
    {
        if (currentDatabase != null && !since.isEmpty())
        {
            currentDatabase.follow(since, project.getRenames());
            notifyListeners();
        }
    }

    /**
     * Reads which file a project file belongs to.
     *
     * @param jstudioFile the project file
     * @return the jar, class file or directory it was saved for, which may no longer exist, or null when it names none
     * @throws IOException if the project file cannot be read
     */
    public static File targetOf(File jstudioFile) throws IOException
    {
        String path = ProjectDatabaseFile.read(jstudioFile).getTargetPath();
        return path == null ? null : new File(path);
    }

    /**
     * Saves the database to its current project file.
     *
     * @throws IOException if no project file is set, no database is open, or writing fails
     */
    public void save() throws IOException
    {
        if (projectFile == null)
        {
            throw new IOException("No project file set");
        }
        saveAs(projectFile);
    }

    /**
     * Saves the database to a file, which becomes the current project file.
     *
     * @param file where to write
     * @throws IOException if no database is open or writing fails
     */
    public void saveAs(File file) throws IOException
    {
        if (currentDatabase == null)
        {
            throw new IOException("No project database to save");
        }
        currentDatabase.touch();
        ProjectDatabaseFile.write(currentDatabase, file);
        projectFile = file;
        dirty = false;
        notifyListeners();
        EventBus.getInstance().post(new StatusMessageEvent(this, "Saved project: " + file.getName()));
    }

    /** Drops the current database; safe to call more than once, though each call notifies listeners. */
    public void close()
    {
        currentDatabase = null;
        projectFile = null;
        dirty = false;
        notifyListeners();
    }

    /** Marks the database as having unsaved changes, and tells the listeners that something in it changed. */
    public void markDirty()
    {
        dirty = true;
        notifyListeners();
    }

    /**
     * Reports whether a database is open.
     *
     * @return true if a database is open
     */
    public boolean hasDatabase()
    {
        return currentDatabase != null;
    }

    /** @return the open database, or null when none is open */
    public ProjectDatabase getDatabase()
    {
        return currentDatabase;
    }

    /**
     * Adds a comment and marks the database dirty; does nothing when no database is open.
     *
     * @param comment the comment
     */
    public void addComment(Comment comment)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getComments().addComment(comment);
            markDirty();
        }
    }

    /**
     * Removes a comment and marks the database dirty; does nothing when no database is open.
     *
     * @param id the comment's id
     */
    public void removeComment(String id)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getComments().removeComment(id);
            markDirty();
        }
    }

    /**
     * Replaces a comment's text and marks the database dirty; does nothing when no database is open.
     *
     * @param id the comment's id
     * @param newText the replacement text
     */
    public void updateComment(String id, String newText)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getComments().updateComment(id, newText);
            markDirty();
        }
    }

    /**
     * Lists the comments attached to a class.
     *
     * @param className the class name the comments were stored under
     * @return the comments, or an empty list when no database is open
     */
    public List<Comment> getCommentsForClass(String className)
    {
        if (currentDatabase != null)
        {
            return currentDatabase.getComments().getCommentsForClass(className);
        }
        return new ArrayList<>();
    }

    /**
     * Adds a bookmark and marks the database dirty; does nothing when no database is open.
     *
     * @param bookmark the bookmark
     */
    public void addBookmark(Bookmark bookmark)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getBookmarks().addBookmark(bookmark);
            markDirty();
        }
    }

    /**
     * Removes a bookmark and marks the database dirty; does nothing when no database is open.
     *
     * @param id the bookmark's id
     */
    public void removeBookmark(String id)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getBookmarks().removeBookmark(id);
            markDirty();
        }
    }

    /**
     * Assigns a bookmark to a quick-access slot and marks the database dirty; does nothing when no database is open.
     *
     * @param slot the slot number, 0 to 9
     * @param bookmark the bookmark to put in it
     */
    public void setQuickSlot(int slot, Bookmark bookmark)
    {
        if (currentDatabase != null)
        {
            currentDatabase.getBookmarks().setQuickSlot(slot, bookmark);
            markDirty();
        }
    }

    /**
     * Lists every bookmark.
     *
     * @return the bookmarks, or an empty list when no database is open
     */
    public List<Bookmark> getAllBookmarks()
    {
        if (currentDatabase != null)
        {
            return currentDatabase.getBookmarks().getAll();
        }
        return new ArrayList<>();
    }

    /**
     * Records where missing classes are looked up and marks the database dirty; does nothing when no database is open.
     *
     * @param libraries the jars and directories
     */
    public void setLibraries(List<File> libraries)
    {
        if (currentDatabase != null)
        {
            currentDatabase.setLibraries(libraries);
            markDirty();
        }
    }

    /**
     * Registers a listener for database changes, ignoring one already registered.
     *
     * @param listener the listener
     */
    public void addListener(DatabaseChangeListener listener)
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
    public void removeListener(DatabaseChangeListener listener)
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
        for (DatabaseChangeListener listener : listeners)
        {
            listener.onDatabaseChanged(currentDatabase, dirty);
        }
    }

    /** A callback for when the database is opened, created, changed, saved or closed. */
    public interface DatabaseChangeListener
    {
        /**
         * Called after the database changes.
         *
         * @param database the current database, or null after close
         * @param dirty whether it has unsaved changes
         */
        void onDatabaseChanged(ProjectDatabase database, boolean dirty);
    }
}
