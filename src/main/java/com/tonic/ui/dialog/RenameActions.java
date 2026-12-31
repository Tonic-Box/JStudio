package com.tonic.ui.dialog;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.MissingClassesException;
import com.tonic.service.ProjectRenames;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.yabr.parser.MissingClassPolicy;

/** Asks for new names of classes, methods and fields and renames them across the project. */
public final class RenameActions
{

    private final MainFrame mainFrame;

    /**
     * Creates the actions of a main window.
     *
     * @param mainFrame the window to ask and report in
     */
    public RenameActions(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /**
     * Asks for a new name of a class, and selects it in the navigator once it is renamed.
     *
     * @param entry the class
     */
    public void renameClass(ClassEntryModel entry)
    {
        String oldName = entry.getClassName();
        RenameClassDialog dialog = new RenameClassDialog(mainFrame, oldName);
        dialog.setVisible(true);
        String newName = dialog.isConfirmed() ? dialog.getNewClassName() : oldName;
        if (!newName.equals(oldName))
        {
            start("class", oldName.replace('/', '.'), newName.replace('/', '.'), (project, missing) ->
            {
                ProjectRenames.renameClass(mainFrame, project, oldName, newName, missing);
                return 1;
            }, () -> mainFrame.getNavigatorPanel().selectClass(newName));
        }
    }

    /**
     * Asks for a new name of a method, which the methods it overrides and those that override it are given too.
     *
     * @param method the method
     */
    public void renameMethod(MethodEntryModel method)
    {
        String oldName = method.getName();
        RenameMethodDialog dialog = new RenameMethodDialog(mainFrame, oldName, method.getDescriptor());
        dialog.setVisible(true);
        String newName = dialog.isConfirmed() ? dialog.getNewMethodName() : oldName;
        if (!newName.equals(oldName))
        {
            start("method", oldName, newName, (project, missing) -> ProjectRenames.renameMethod(mainFrame, project, method, newName, missing), () ->
            {
            });
        }
    }

    /**
     * Asks for a new name of a field.
     *
     * @param field the field
     */
    public void renameField(FieldEntryModel field)
    {
        String oldName = field.getName();
        RenameFieldDialog dialog = new RenameFieldDialog(mainFrame, oldName, field.getDescriptor());
        dialog.setVisible(true);
        String newName = dialog.isConfirmed() ? dialog.getNewFieldName() : oldName;
        if (!newName.equals(oldName))
        {
            start("field", oldName, newName, (project, missing) ->
            {
                ProjectRenames.renameField(mainFrame, project, field, newName, missing);
                return 1;
            }, () ->
            {
            });
        }
    }

    private void start(String kind, String oldName, String newName, Rename rename, Runnable then)
    {
        start(kind, oldName, newName, rename, then, ProjectService.getInstance().getCurrentProject(), MissingClassPolicy.FAIL);
    }

    private void start(String kind, String oldName, String newName, Rename rename, Runnable then, ProjectModel project, MissingClassPolicy missing)
    {
        String label = "Rename " + kind + " " + oldName;
        BackgroundTask.start(label, progress ->
        {
            int renamed = rename.applyTo(project, missing);
            return "Renamed " + kind + ": " + oldName + " -> " + newName + (renamed > 1 ? " in " + renamed + " classes" : "");
        }, outcome ->
        {
            mainFrame.getConsolePanel().log(outcome);
            mainFrame.getStatusBar().setMessage(outcome);
            then.run();
        }, failure ->
        {
            if (failure instanceof MissingClassesException)
            {
                MissingClassesPrompt.ask(mainFrame, project, (MissingClassesException) failure, policy -> start(kind, oldName, newName, rename, then, project, policy));
                return;
            }
            BackgroundEdit.showFailure(mainFrame, label, failure);
        });
    }

    @FunctionalInterface
    private interface Rename
    {
        int applyTo(ProjectModel project, MissingClassPolicy missing);
    }
}
