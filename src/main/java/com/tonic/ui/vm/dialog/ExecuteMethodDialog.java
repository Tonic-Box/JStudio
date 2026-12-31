package com.tonic.ui.vm.dialog;

import com.tonic.model.MethodEntryModel;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.Icons;
import com.tonic.service.vm.DebuggedRun;
import com.tonic.service.vm.IsolatedRun;
import com.tonic.ui.vm.MethodSelectorPanel;
import com.tonic.ui.vm.RunBar;
import com.tonic.ui.vm.arguments.ArgumentsPanel;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.live.value.ValueParseException;
import com.tonic.ui.vm.dialog.result.ExecutionResultPanel;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSplitPane;
import javax.swing.WindowConstants;

/** Runs a method the user picks with the arguments they enter, in a VM of its own, and shows what came of it. */
public class ExecuteMethodDialog extends JDialog
{

    private static final Dimension SIZE = new Dimension(1150, 720);
    private static final Dimension SMALLEST = new Dimension(900, 600);
    private static final int LEFT_WIDTH = 420;
    private static final int SELECTOR_HEIGHT = 300;

    private final ExecutionResultPanel resultPanel = new ExecutionResultPanel();
    private final ArgumentsPanel arguments = new ArgumentsPanel(false);
    private final RunBar runBar = new RunBar("Execute", this::execute);
    private final JButton debugButton = new JButton("Debug", Icons.getIcon("debug"));
    private final JCheckBox stubCalls = new JCheckBox("Stub calls");
    private final JLabel signature = new JLabel("No method selected");
    private final JLabel status = new JLabel("Double-click a method to select it");
    private transient MethodEntry selected;

    /**
     * Creates the dialog.
     *
     * @param parent the window the dialog belongs to
     * @param method the method selected at first, or null for none
     * @param debug true to have the keyboard on the button that debugs, false on the one that runs
     */
    public ExecuteMethodDialog(Frame parent, MethodEntryModel method, boolean debug)
    {
        super(parent, debug ? "Debug Method" : "Execute Method", true);
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        MethodSelectorPanel selector = new MethodSelectorPanel("Method Browser");
        selector.setOnMethodSelected(selected -> select(selected.getMethodEntry()));
        stubCalls.setOpaque(false);
        stubCalls.setToolTipText("Answer every call the method makes with zero, false or null instead of running it");
        debugButton.setToolTipText("Stop in front of the first instruction and step through the method in the Debugger tab");
        debugButton.setEnabled(false);
        debugButton.addActionListener(event -> debug());
        runBar.add(debugButton);
        runBar.add(stubCalls);

        JPanel call = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout());
        signature.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_SMALL));
        call.add(signature, BorderLayout.NORTH);
        call.add(arguments, BorderLayout.CENTER);

        JSplitPane left = new JSplitPane(JSplitPane.VERTICAL_SPLIT, selector, call);
        left.setDividerLocation(SELECTOR_HEIGHT);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, resultPanel);
        split.setDividerLocation(LEFT_WIDTH);

        JPanel content = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout(0, UIConstants.SPACING_SMALL));
        content.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_MEDIUM));
        content.add(runBar, BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER);
        content.add(status, BorderLayout.SOUTH);
        setContentPane(content);
        if (method != null)
        {
            selector.showSelected(method);
            select(method.getMethodEntry());
        }
        setSize(SIZE);
        setMinimumSize(SMALLEST);
        setLocationRelativeTo(parent);
        if (debug)
        {
            addWindowListener(new WindowAdapter()
            {
                @Override
                public void windowOpened(WindowEvent event)
                {
                    debugButton.requestFocusInWindow();
                }
            });
        }
    }

    private void select(MethodEntry method)
    {
        if (runBar.isRunning())
        {
            status.setText("Stop the run before selecting another method");
            return;
        }
        String text = describe(method);
        signature.setText(text);
        signature.setToolTipText(text);
        arguments.setMethod(method);
        resultPanel.setMethodContext(method);
        status.setText("Ready to execute " + method.getOwnerName() + "." + method.getName());
        runBar.setReady(true);
        selected = method;
        showDebugButton();
    }

    private void showDebugButton()
    {
        debugButton.setEnabled(selected != null && selected.getCodeAttribute() != null && !runBar.isRunning());
    }

    private static String describe(MethodEntry method)
    {
        int visibility = method.getAccess() & (AccessFlags.ACC_PUBLIC | AccessFlags.ACC_PRIVATE | AccessFlags.ACC_PROTECTED);
        String access = visibility == AccessFlags.ACC_PUBLIC ? "public " : visibility == AccessFlags.ACC_PRIVATE ? "private " : visibility == AccessFlags.ACC_PROTECTED ? "protected " : "";
        String owner = (method.getAccess() & AccessFlags.ACC_STATIC) != 0 ? "static " : "";
        return access + owner + DescriptorParser.formatFieldDescriptor(DescriptorParser.returnDescriptor(method.getDesc())) + " " + method.getName() + "(" + DescriptorParser.formatMethodParams(method.getDesc()) + ")";
    }

    private CallArguments readCall()
    {
        try
        {
            CallArguments call = arguments.read();
            runBar.saveLimits();
            return call;
        }
        catch (ValueParseException e)
        {
            status.setText(e.getMessage());
            return null;
        }
    }

    private void debug()
    {
        CallArguments call = readCall();
        if (call == null || runBar.isRunning())
        {
            return;
        }
        DebuggedRun run = new DebuggedRun(ProjectService.getInstance().getCurrentProject(), call, stubCalls.isSelected());
        runBar.run(run::start, run::stop, session -> dispose(), failure ->
        {
            showDebugButton();
            status.setText(Failures.describe(failure));
        });
        showDebugButton();
    }

    private void execute()
    {
        CallArguments call = readCall();
        if (call == null)
        {
            return;
        }
        IsolatedRun run = new IsolatedRun(call, stubCalls.isSelected());
        resultPanel.showExecuting();
        status.setText("Executing " + call.getMethod().getName());
        runBar.run(run::trace, run::stop, result -> show(call, result), failure -> show(call, ExecutionResult.notRun(Failures.describe(failure))));
        showDebugButton();
    }

    private void show(CallArguments call, ExecutionResult result)
    {
        showDebugButton();
        resultPanel.displayResult(call, result);
        status.setText((result.isSuccess() ? "Returned " : "Failed: ") + result.getSummary());
    }

    @Override
    public void dispose()
    {
        runBar.stop();
        super.dispose();
    }
}
