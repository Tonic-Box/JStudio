package com.tonic.ui.file;

import com.tonic.model.ProjectDatabase;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.OpenedProject;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectSaver;
import com.tonic.service.ProjectService;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.service.history.SavedEdits;
import com.tonic.ui.JStudio;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.ui.util.RecentFilesManager;
import com.tonic.util.Failures;

import javax.swing.JOptionPane;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTargetDropEvent;
import java.io.File;
import java.io.IOException;
import java.text.DateFormat;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Opens, extends, saves and closes the main window's project, asking before anything unsaved is dropped. */
public final class ProjectLifecycle
{

    private static final int EDIT_PATIENCE_SECONDS = 3;
    private static final String PROJECT_KIND = "JStudio projects";
    private static final String PROJECT_EXTENSION = "jstudio";

    private final MainFrame mainFrame;

    /**
     * Creates the lifecycle of a main window's project.
     *
     * @param mainFrame the window
     */
    public ProjectLifecycle(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
        ProjectDatabaseService.getInstance().addListener((database, dirty) -> updateTitle());
        LocalHistoryService.getInstance().addListener(this::updateTitle);
    }

    /** Asks for jars, class files or directories to open and, when a project is open, whether to add them to it or replace it. */
    public void showOpenDialog()
    {
        openOrAppend(FileDialogs.openSeveral(mainFrame, "Open", true, "Jars, zips and class files", "jar", "zip", "class"));
    }

    /**
     * Opens a jar or zip, class file or directory in place of the open project.
     *
     * @param path the path of the file or directory
     */
    public void openFile(String path)
    {
        open(new File(path), null, List.of());
    }

    /** Asks for a project file and opens the file it belongs to, asking where that is when it is not found. */
    public void showOpenProjectDialog()
    {
        File projectFile = FileDialogs.open(mainFrame, "Open JStudio Project", PROJECT_KIND, PROJECT_EXTENSION);
        if (projectFile == null)
        {
            return;
        }
        try
        {
            File target = existingTarget(projectFile);
            if (target != null)
            {
                open(target, projectFile, List.of());
            }
        }
        catch (IOException e)
        {
            mainFrame.showError("Failed to open project: " + e.getMessage());
        }
    }

    private File existingTarget(File projectFile) throws IOException
    {
        File target = ProjectDatabaseService.targetOf(projectFile);
        if (target != null && target.exists())
        {
            return target;
        }
        File beside = target == null ? null : new File(projectFile.getParentFile(), target.getName());
        if (beside != null && beside.exists())
        {
            return beside;
        }
        mainFrame.showWarning(target == null ? projectFile.getName() + " does not say which file it belongs to. Choose that file next." : target.getPath() + ", which this project belongs to, was not found. Choose where it is now.");
        return FileDialogs.open(mainFrame, "Open the File of " + projectFile.getName(), "Jars, zips and class files", "jar", "zip", "class");
    }

    /**
     * Accepts a drop of jars, class files and directories, ignoring anything else, and opens or adds them as the open dialog does.
     *
     * @param event the drop, completed by this method
     */
    @SuppressWarnings("unchecked")
    public void handleFileDrop(DropTargetDropEvent event)
    {
        event.acceptDrop(DnDConstants.ACTION_COPY);
        try
        {
            List<File> dropped = (List<File>) event.getTransferable().getTransferData(DataFlavor.javaFileListFlavor);
            List<File> usable = dropped.stream().filter(ProjectLifecycle::canOpen).collect(Collectors.toList());
            event.dropComplete(!usable.isEmpty());
            if (usable.isEmpty())
            {
                mainFrame.showWarning("Only jars, zips, class files and directories can be opened.");
                return;
            }
            openOrAppend(usable);
        }
        catch (UnsupportedFlavorException | IOException e)
        {
            event.dropComplete(false);
            mainFrame.showError("The dropped files cannot be read: " + e.getMessage());
        }
    }

    private static boolean canOpen(File file)
    {
        String name = file.getName().toLowerCase(Locale.ROOT);
        return file.isDirectory() || name.endsWith(".jar") || name.endsWith(".zip") || name.endsWith(".class");
    }

    private void openOrAppend(List<File> files)
    {
        if (files.isEmpty())
        {
            return;
        }
        int choice = ProjectService.getInstance().hasProject() ? askAppendOrReplace(files.size()) : 1;
        if (choice == 0)
        {
            append(files);
        }
        else if (choice == 1)
        {
            open(files.get(0), null, files.subList(1, files.size()));
        }
    }

    private int askAppendOrReplace(int files)
    {
        String question = "A project is already open. What should happen with " + (files == 1 ? "the file?" : "the " + files + " files?");
        String[] options = {"Add to Project", "Replace Project", "Cancel"};
        return JOptionPane.showOptionDialog(mainFrame, question, "Project Already Open", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
    }

    private void append(List<File> files)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        BackgroundTask.startCancellable("Adding files", progress -> ProjectService.getInstance().append(project, files, progress), added -> mainFrame.getConsolePanel().log("Added " + added + " classes"), failure -> showFailure("The files could not be added", failure));
    }

    private void open(File source, File databaseFile, List<File> appendAfter)
    {
        open(source, databaseFile, () ->
        {
            RecentFilesManager.getInstance().addFile(source);
            if (!appendAfter.isEmpty())
            {
                append(List.copyOf(appendAfter));
            }
        });
    }

    private void open(File source, File databaseFile, Runnable then)
    {
        BackgroundTask.startCancellable("Opening " + source.getName(), progress -> OpenedProject.read(source, databaseFile, progress), opened -> decideOnSavedEdits(opened, then), failure -> showFailure(source.getName() + " could not be opened", failure));
    }

    private void decideOnSavedEdits(OpenedProject opened, Runnable then)
    {
        SavedEdits edits = opened.getUndecidedEdits();
        if (edits == null)
        {
            show(opened, then);
            return;
        }
        String name = opened.getProject().getProjectName();
        String saved = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(edits.getSnapshot().getTimestampMs()));
        String question = name + " has changed since your edits of " + saved + " were saved.\n\n"
                + "Applying them brings back the classes as they were saved, without what is new in the file.\n"
                + "Either way both versions stay available: your edits in Local History, the file as it is on disk.";
        String[] options = {"Use the File as It Is", "Apply My Edits", "Cancel"};
        int choice = JOptionPane.showOptionDialog(mainFrame, question, "File Has Changed", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options, options[0]);
        if (choice == 0)
        {
            finishOpening(opened, "Opening " + name, OpenedProject::leaveSavedEdits, then);
        }
        else if (choice == 1)
        {
            finishOpening(opened, "Applying saved edits", OpenedProject::applySavedEdits, then);
        }
    }

    private void finishOpening(OpenedProject opened, String title, Decision decision, Runnable then)
    {
        BackgroundTask.start(title, progress ->
        {
            decision.carryOut(opened);
            return opened;
        }, decided -> show(decided, then), failure ->
        {
            showFailure("The saved edits could not be handled, so the file is opened as it is", failure);
            show(opened, then);
        });
    }

    /**
     * Makes a project that was read the open one, after asking about unsaved work in the one it replaces. When that was saved over what was read, the project is read again.
     *
     * @param opened the project that was read
     * @param then run once it is open, and not at all when the user keeps the previous project
     */
    public void show(OpenedProject opened, Runnable then)
    {
        leaveProject(() ->
        {
            if (opened.getHistory().isOutdated())
            {
                open(opened.getProject().getSourceFile(), opened.getProject().getDatabaseFile(), then);
                return;
            }
            replace(opened);
            then.run();
            if (opened.getProblem() != null)
            {
                mainFrame.showWarning(opened.getProblem());
            }
        });
    }

    /**
     * Makes a project the open one without asking about the one it replaces.
     *
     * @param opened the project
     */
    public void replace(OpenedProject opened)
    {
        mainFrame.getLiveTools().detach();
        opened.makeCurrent();
    }

    /** Closes the project after asking about unsaved work. */
    public void closeProject()
    {
        leaveProject(() ->
        {
            mainFrame.getLiveTools().detach();
            ProjectService.getInstance().closeProject();
            ProjectDatabaseService.getInstance().close();
            LocalHistoryService.getInstance().detach();
            mainFrame.getProjectViews().showNoProject();
            updateTitle();
        });
    }

    /**
     * Asks what to do with source that was typed but not compiled and with unsaved changes, if there are any, once an edit or save that is still running is done. One that takes long can be left running.
     *
     * @param next run when nothing is unsaved any more or the user gives it up, and not at all when the user cancels or saving fails
     */
    public void leaveProject(Runnable next)
    {
        leaveProject(List.of(), next);
    }

    private void leaveProject(List<String> discarded, Runnable next)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project != null && project.getEditLock().isLocked())
        {
            BackgroundTask.start("Finishing the running edit", progress -> isIdleSoon(project), idle -> leaveRunningEdit(idle, discarded, next), failure -> showFailure("The running edit could not be waited for", failure));
            return;
        }
        List<String> typed = mainFrame.getEditorPanel().getUncompiledClasses();
        if (!discarded.containsAll(typed) && !confirmsDiscarding(mainFrame, typed))
        {
            return;
        }
        if (project == null || !isUnsaved(project))
        {
            next.run();
            return;
        }
        String[] options = {"Save", "Don't Save", "Cancel"};
        int choice = JOptionPane.showOptionDialog(mainFrame, "Save the changes to " + project.getProjectName() + "?", "Unsaved Changes", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0)
        {
            save(project, () -> leaveProject(typed, next));
        }
        else if (choice == 1)
        {
            next.run();
        }
    }

    private static boolean isIdleSoon(ProjectModel project) throws InterruptedException
    {
        boolean idle = project.getEditLock().tryLock(EDIT_PATIENCE_SECONDS, TimeUnit.SECONDS);
        if (idle)
        {
            project.getEditLock().unlock();
        }
        return idle;
    }

    private void leaveRunningEdit(boolean idle, List<String> discarded, Runnable next)
    {
        String[] options = {"Keep Waiting", "Leave Without Saving", "Cancel"};
        int choice = idle ? 0 : JOptionPane.showOptionDialog(mainFrame, "An edit of the project is still running.\nLeaving now loses it and everything that is not saved yet.", "Edit Still Running", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        if (choice == 0)
        {
            leaveProject(discarded, next);
        }
        else if (choice == 1)
        {
            next.run();
        }
    }

    /**
     * Asks whether classes may be removed when source was typed for them but not compiled, which goes with them.
     *
     * @param mainFrame the window to ask over
     * @param classNames the internal names of the classes
     * @return true if they may, which needs no asking when nothing was typed
     */
    public static boolean confirmsRemoving(MainFrame mainFrame, Collection<String> classNames)
    {
        List<String> typed = mainFrame.getEditorPanel().getUncompiledClasses(classNames);
        return typed.isEmpty() || confirmsDiscarding(mainFrame, typed);
    }

    /**
     * Asks whether source that was typed but not compiled may be dropped.
     *
     * @param mainFrame the window to ask over
     * @param classes the names of the classes it was typed for
     * @return true if it may
     */
    public static boolean confirmsDiscarding(MainFrame mainFrame, List<String> classes)
    {
        String shown = classes.stream().limit(5).collect(Collectors.joining(", ")) + (classes.size() > 5 ? " and " + (classes.size() - 5) + " more" : "");
        String[] options = {"Discard Typed Source", "Cancel"};
        return JOptionPane.showOptionDialog(mainFrame, "You typed source that is not compiled yet, and it will be lost: " + shown, "Source Not Compiled", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0;
    }

    private static boolean isUnsaved(ProjectModel project)
    {
        return project.isDirty() || ProjectDatabaseService.getInstance().isDirty();
    }

    /** Saves the project's edits, history, comments and bookmarks, asking for a jar to keep them in when the project was not read from a file. */
    public void saveProject()
    {
        withProject(project -> save(project, () ->
        {
        }));
    }

    /** Asks for another project file to keep comments and bookmarks in from now on, and saves the project. */
    public void saveProjectAs()
    {
        withProject(project ->
        {
            File current = ProjectDatabaseService.getInstance().getProjectFile();
            File file = FileDialogs.save(mainFrame, "Save Project As", current != null ? current.getName() : "project.jstudio", PROJECT_KIND, PROJECT_EXTENSION);
            if (file != null)
            {
                withSourceFile(project, () -> store(project, () -> ProjectDatabaseService.getInstance().saveAs(file), () ->
                {
                }));
            }
        });
    }

    private void withProject(Consumer<ProjectModel> action)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            mainFrame.showWarning("No project is open.");
            return;
        }
        action.accept(project);
    }

    private void save(ProjectModel project, Runnable next)
    {
        withSourceFile(project, () -> store(project, () -> ProjectDatabaseService.getInstance().save(), next));
    }

    private void withSourceFile(ProjectModel project, Runnable next)
    {
        if (project.getSourceFile() != null)
        {
            next.run();
            return;
        }
        File jar = FileDialogs.save(mainFrame, "Save the Classes as a Jar", project.getProjectName().replaceAll("[^\\w.-]", "_") + ".jar", "Jars", "jar");
        if (jar == null || !confirmsReplacingNotes(jar))
        {
            return;
        }
        BackgroundTask.start("Writing " + jar.getName(), progress ->
        {
            ProjectSaver.saveAsSource(project, jar);
            return jar;
        }, written ->
        {
            ProjectDatabaseService.getInstance().followSourceFile(project);
            RecentFilesManager.getInstance().addFile(written);
            next.run();
        }, failure -> showFailure("The project could not be saved", failure));
    }

    private boolean confirmsReplacingNotes(File jar)
    {
        File notes = ProjectDatabase.getDefaultProjectFile(jar.getAbsoluteFile());
        if (!notes.exists() && !new File(notes.getPath() + ".history").exists())
        {
            return true;
        }
        String question = "There are already comments, bookmarks or edits saved for a file named " + jar.getName() + " in this folder. Replace them?";
        return JOptionPane.showConfirmDialog(mainFrame, question, "Replace Saved Project", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    private void store(ProjectModel project, DatabaseWrite database, Runnable next)
    {
        try
        {
            database.write();
        }
        catch (IOException e)
        {
            showFailure("The comments and bookmarks could not be saved", e);
            return;
        }
        String name = ProjectDatabaseService.getInstance().getProjectFile().getName();
        BackgroundTask.start("Saving", progress ->
        {
            ProjectSaver.saveEdits(project);
            return project;
        }, saved ->
        {
            updateTitle();
            reportSaved(name);
            next.run();
        }, failure -> showFailure("The edits could not be saved", failure));
    }

    private void reportSaved(String name)
    {
        List<String> typed = mainFrame.getEditorPanel().getUncompiledClasses();
        String saved = "Project saved: " + name;
        mainFrame.getConsolePanel().log(typed.isEmpty() ? saved : saved + " - without the source typed but not compiled in " + String.join(", ", typed));
        mainFrame.getStatusBar().setMessage(typed.isEmpty() ? "Project saved" : "Project saved, without source that is not compiled yet");
    }

    /** Keeps the project as it is under a name of the user's in the local history. */
    public void createCheckpoint()
    {
        withProject(project ->
        {
            String name = JOptionPane.showInputDialog(mainFrame, "Checkpoint name:", "Create Checkpoint", JOptionPane.PLAIN_MESSAGE);
            if (name == null)
            {
                return;
            }
            String label = name.isBlank() ? Snapshot.Trigger.MANUAL.getDefaultLabel() : name.trim();
            BackgroundTask.start("Creating checkpoint", progress -> ProjectEdits.checkpoint(project, label), created -> mainFrame.getStatusBar().setMessage(created != null ? "Checkpoint created: " + label : "Nothing changed since the last checkpoint"), failure -> showFailure("The checkpoint could not be created", failure));
        });
    }

    private void showFailure(String what, Throwable failure)
    {
        mainFrame.showError(what + ": " + Failures.describe(failure));
    }

    /** Shows the project's name in the window title, with a star while it holds unsaved changes. */
    public void updateTitle()
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        String title = project == null
                ? JStudio.APP_NAME + " " + JStudio.APP_VERSION
                : JStudio.APP_NAME + " - " + project.getProjectName() + (isUnsaved(project) ? " *" : "");
        if (!title.equals(mainFrame.getTitle()))
        {
            mainFrame.setTitle(title);
        }
    }

    @FunctionalInterface
    private interface Decision
    {
        void carryOut(OpenedProject opened) throws IOException;
    }

    @FunctionalInterface
    private interface DatabaseWrite
    {
        void write() throws IOException;
    }
}
