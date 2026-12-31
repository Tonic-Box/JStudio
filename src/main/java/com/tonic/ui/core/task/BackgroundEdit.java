package com.tonic.ui.core.task;

import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ProjectEdits;
import com.tonic.util.Failures;

import javax.swing.JOptionPane;
import java.awt.Component;
import java.util.function.Consumer;

/** Runs edits of a project as background tasks, telling the user when one fails. */
public final class BackgroundEdit
{

    private BackgroundEdit()
    {
    }

    /**
     * Starts an edit.
     *
     * @param <T> the edit's result type
     * @param parent the component the edit was asked for in, which posts the change and owns the failure message
     * @param project the project to edit
     * @param label what the edit is called, in the status bar, in the history and in the failure message
     * @param trigger what the edit is
     * @param edit the edit
     * @param done receives the edit's result on the event thread, after the change was announced
     */
    public static <T> void start(Component parent, ProjectModel project, String label, Snapshot.Trigger trigger, ProjectEdits.Edit<T, ?> edit, Consumer<T> done)
    {
        start(parent, project, label, trigger, edit, done, () ->
        {
        });
    }

    /**
     * Starts an edit whose failure the asker has to react to, besides the user being told.
     *
     * @param <T> the edit's result type
     * @param parent the component the edit was asked for in, which posts the change and owns the failure message
     * @param project the project to edit
     * @param label what the edit is called, in the status bar, in the history and in the failure message
     * @param trigger what the edit is
     * @param edit the edit
     * @param done receives the edit's result on the event thread, after the change was announced
     * @param failed run on the event thread before the user is told of a failure
     */
    public static <T> void start(Component parent, ProjectModel project, String label, Snapshot.Trigger trigger, ProjectEdits.Edit<T, ?> edit, Consumer<T> done, Runnable failed)
    {
        BackgroundTask.start(label, progress -> ProjectEdits.apply(parent, project, label, trigger, edit), done, failure ->
        {
            failed.run();
            showFailure(parent, label, failure);
        });
    }

    /**
     * Tells the user that an edit failed.
     *
     * @param parent the component the edit was asked for in
     * @param label what the edit is called
     * @param failure why it failed
     */
    public static void showFailure(Component parent, String label, Throwable failure)
    {
        JOptionPane.showMessageDialog(parent, label + " failed: " + Failures.describe(failure), label, JOptionPane.ERROR_MESSAGE);
    }
}
