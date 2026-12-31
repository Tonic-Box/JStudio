package com.tonic.ui.vm.dialog.result;

import com.tonic.yabr.parser.MethodEntry;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.ui.vm.testgen.FuzzTestGeneratorDialog;
import com.tonic.ui.vm.testgen.TestGeneratorDialog;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import java.awt.*;

/** Shows one VM run's outcome: a summary bar above call trace, console and statistics tabs, with buttons to save the run as a test or fuzz the method. */
public class ExecutionResultPanel extends ThemedJPanel
{

    private final SummaryBar summaryBar;
    private final JTabbedPane detailsTabs;
    private final CallTracePanel callTracePanel;
    private final ConsoleOutputPanel consolePanel;
    private final StatisticsPanel statsPanel;
    private final JButton saveAsTestButton;
    private final JButton fuzzTestButton;

    private ExecutionResult currentResult;
    private MethodEntry method;
    private CallArguments call;

    /** Creates the panel showing no result. */
    public ExecutionResultPanel()
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout(0, UIConstants.SPACING_MEDIUM));

        JPanel topPanel = new JPanel();
        topPanel.setLayout(new BoxLayout(topPanel, BoxLayout.Y_AXIS));

        summaryBar = new SummaryBar();
        summaryBar.setAlignmentX(Component.LEFT_ALIGNMENT);
        topPanel.add(summaryBar);

        JPanel toolbarPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        toolbarPanel.setAlignmentX(Component.LEFT_ALIGNMENT);
        toolbarPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 32));

        fuzzTestButton = new JButton("Fuzz & Generate Tests...");
        fuzzTestButton.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        fuzzTestButton.setEnabled(false);
        fuzzTestButton.setToolTipText("Run method with varied inputs and generate comprehensive tests");
        fuzzTestButton.addActionListener(e -> openFuzzTestDialog());
        toolbarPanel.add(fuzzTestButton);

        saveAsTestButton = new JButton("Save Execution as Test...");
        saveAsTestButton.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        saveAsTestButton.setEnabled(false);
        saveAsTestButton.setToolTipText("Generate a test from the current execution result");
        saveAsTestButton.addActionListener(e -> openTestGeneratorDialog());
        toolbarPanel.add(saveAsTestButton);

        topPanel.add(toolbarPanel);

        add(topPanel, BorderLayout.NORTH);

        callTracePanel = new CallTracePanel();
        consolePanel = new ConsoleOutputPanel();
        statsPanel = new StatisticsPanel();

        detailsTabs = new JTabbedPane(JTabbedPane.TOP);
        detailsTabs.setBackground(JStudioTheme.getBgPrimary());
        detailsTabs.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        detailsTabs.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Details", TitledBorder.LEFT, TitledBorder.TOP, JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE).deriveFont(Font.BOLD), JStudioTheme.getTextPrimary()));

        detailsTabs.addTab("Call Trace", callTracePanel);
        detailsTabs.addTab("Console", consolePanel);
        detailsTabs.addTab("Statistics", statsPanel);

        add(detailsTabs, BorderLayout.CENTER);
    }

    /**
     * Shows the outcome of a run.
     *
     * @param call what was run
     * @param result how it ended
     */
    public void displayResult(CallArguments call, ExecutionResult result)
    {
        this.call = call;
        this.currentResult = result;
        summaryBar.update(result);
        callTracePanel.update(result.getMethodCalls());
        consolePanel.update(result.getStandardOutput(), result.getStandardError());
        statsPanel.update(result);
        saveAsTestButton.setEnabled(result.isSuccess() || result.getThrownClass() != null);
        boolean printed = !result.getStandardOutput().isEmpty() || !result.getStandardError().isEmpty();
        detailsTabs.setSelectedComponent(printed ? consolePanel : result.getMethodCalls().isEmpty() ? statsPanel : callTracePanel);
    }

    /**
     * Forgets the shown result and offers to fuzz another method.
     *
     * @param method the method
     */
    public void setMethodContext(MethodEntry method)
    {
        clear();
        this.method = method;
        fuzzTestButton.setEnabled(true);
    }

    private void openTestGeneratorDialog()
    {
        TestGeneratorDialog dialog = new TestGeneratorDialog(SwingUtilities.getWindowAncestor(this));
        dialog.setExecutionResult(currentResult, call);
        dialog.setVisible(true);
    }

    private void openFuzzTestDialog()
    {
        FuzzTestGeneratorDialog dialog = new FuzzTestGeneratorDialog(SwingUtilities.getWindowAncestor(this));
        dialog.setMethod(method);
        dialog.setVisible(true);
    }

    /** Puts every view into its running state. */
    public void showExecuting()
    {
        clear();
        summaryBar.showExecuting();
    }

    /** Clears the shown result, keeping the method context. */
    public void clear()
    {
        summaryBar.showEmpty();
        callTracePanel.showEmpty();
        consolePanel.clear();
        statsPanel.showEmpty();
        saveAsTestButton.setEnabled(false);
    }
}
