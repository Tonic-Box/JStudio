package com.tonic.ui.vm;

import com.tonic.service.vm.VMExecutionService;
import com.tonic.model.MethodEntryModel;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.vm.dialog.ExecuteMethodDialog;
import com.tonic.util.Failures;

import javax.swing.JOptionPane;

/** What the user can have the bytecode VM do. */
public final class VmCommands
{
    private final MainFrame window;

    /**
     * Creates the commands of a window.
     *
     * @param window the window to show dialogs over
     */
    public VmCommands(MainFrame window)
    {
        this.window = window;
    }

    /**
     * Opens the dialog that runs a method, or steps through it, with arguments the user gives.
     *
     * @param method the method chosen at first, or null for the one at the caret
     * @param debug whether to offer debugging first
     */
    public void execute(MethodEntryModel method, boolean debug)
    {
        new ExecuteMethodDialog(window, method != null ? method : window.getEditorPanel().getCurrentMethod(), debug).setVisible(true);
    }

    /** Makes the VM ready to run code of the project. */
    public void initialize()
    {
        attempt("initialized", VMExecutionService.getInstance()::initialize);
        ConsoleLogService.getInstance().info("The VM has " + ProjectService.getInstance().getCurrentProject().getClassCount() + " classes of the project");
    }

    /** Starts over with an empty heap. */
    public void reset()
    {
        if (!VMExecutionService.getInstance().isInitialized())
        {
            window.showInfo("VM is not initialized.");
            return;
        }
        attempt("reset", VMExecutionService.getInstance()::reset);
    }

    private void attempt(String done, Runnable action)
    {
        try
        {
            action.run();
            window.getStatusBar().setMessage("VM " + done);
        }
        catch (RuntimeException failure)
        {
            ConsoleLogService.getInstance().error("The VM could not be " + done, failure);
            window.showError("The VM could not be " + done + ": " + Failures.describe(failure));
        }
    }

    /** Shows what state the VM is in. */
    public void showStatus()
    {
        JOptionPane.showMessageDialog(window, VMExecutionService.getInstance().getVMStatus(), "VM Status", JOptionPane.INFORMATION_MESSAGE);
    }
}
