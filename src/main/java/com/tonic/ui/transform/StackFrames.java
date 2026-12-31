package com.tonic.ui.transform;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.yabr.analysis.ClassFactory;

/** Computes the stack map frames of a class again. */
public final class StackFrames
{
    private StackFrames()
    {
    }

    /**
     * Computes the frames of the class in front, for all of its methods.
     *
     * @param window the window
     */
    public static void recompute(MainFrame window)
    {
        ClassEntryModel current = window.getEditorPanel().getCurrentClass();
        BackgroundEdit.start(window, ProjectService.getInstance().getCurrentProject(), "Recompute frames of " + current.getSimpleName(), Snapshot.Trigger.TRANSFORM, edited ->
        {
            ClassFactory.computeFrames(current.getClassFile());
            current.bytecodeChanged();
            return current.getClassName();
        }, name -> ConsoleLogService.getInstance().info("Recomputed the stack frames of " + name));
    }
}
