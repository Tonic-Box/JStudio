package com.tonic.ui.vm.testgen;

import com.tonic.service.vm.testgen.TestCase;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.service.vm.model.MethodCall;
import java.awt.Dimension;
import java.awt.Window;
import java.util.List;
import java.util.function.Supplier;
import javax.swing.JDialog;

/** Shows the JUnit test that repeats one run or one call of a trace. */
public class TestGeneratorDialog extends JDialog
{

    private static final Dimension SIZE = new Dimension(860, 560);

    private final TestPreviewPanel preview = new TestPreviewPanel();

    /**
     * Creates the dialog without a call.
     *
     * @param owner the window the dialog belongs to
     */
    public TestGeneratorDialog(Window owner)
    {
        super(owner, "Generate JUnit Test", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        setContentPane(preview);
        setSize(SIZE);
        setLocationRelativeTo(owner);
    }

    /**
     * Makes the test repeat a call of a trace.
     *
     * @param call the call
     */
    public void setMethodCall(MethodCall call)
    {
        show(call.getOwnerClass(), call.getMethodName(), () -> TestCase.of(call));
    }

    /**
     * Makes the test repeat a run.
     *
     * @param result how the run ended
     * @param call what was run
     */
    public void setExecutionResult(ExecutionResult result, CallArguments call)
    {
        show(call.getMethod().getOwnerName(), call.getMethod().getName(), () -> TestCase.of(call, result));
    }

    private void show(String className, String methodName, Supplier<TestCase> testCase)
    {
        preview.suggestNames(className, methodName);
        try
        {
            preview.setCases(List.of(testCase.get()));
        }
        catch (IllegalArgumentException e)
        {
            preview.showProblem("There is no test for this: " + e.getMessage());
        }
    }
}
