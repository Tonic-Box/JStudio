package com.tonic.ui.vm.testgen;

import com.tonic.service.vm.testgen.FuzzResult;
import com.tonic.service.vm.testgen.MethodFuzzer;
import com.tonic.service.vm.testgen.TestCase;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.vm.RunBar;
import com.tonic.ui.vm.arguments.ArgumentsPanel;
import com.tonic.service.vm.arguments.FuzzOptions;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.live.value.ValueParseException;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MethodEntry;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.SpinnerNumberModel;

/** Runs a method over many generated inputs and writes a JUnit test from the runs the user picks. */
public class FuzzTestGeneratorDialog extends JDialog
{

    private static final Dimension SIZE = new Dimension(1200, 800);
    private static final int ARGUMENTS_WIDTH = 420;
    private static final int RESULTS_HEIGHT = 280;
    private static final int MOST_VALUES = 50;

    private final JSpinner iterations = new JSpinner(new SpinnerNumberModel(5, 1, MOST_VALUES, 1));
    private final JCheckBox edgeCases = new JCheckBox("Edge cases", true);
    private final JCheckBox nulls = new JCheckBox("Nulls", true);
    private final JCheckBox random = new JCheckBox("Random", true);
    private final RunBar runBar = new RunBar("Run Fuzz", this::run);
    private final ArgumentsPanel arguments = new ArgumentsPanel(true);
    private final TestPreviewPanel preview = new TestPreviewPanel();
    private final FuzzResultTable results = new FuzzResultTable(this::showTest);
    private final JLabel status = new JLabel("Run the method to get inputs for the test");
    private MethodEntry method;

    /**
     * Creates the dialog without a method.
     *
     * @param owner the window the dialog belongs to
     */
    public FuzzTestGeneratorDialog(Window owner)
    {
        super(owner, "Fuzz and Generate Tests", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel top = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout());
        top.add(runBar, BorderLayout.NORTH);
        top.add(createOptions(), BorderLayout.SOUTH);

        JPanel runs = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout());
        runs.setBorder(BorderFactory.createTitledBorder("Runs"));
        runs.add(new JScrollPane(results), BorderLayout.CENTER);
        runs.add(createSelection(), BorderLayout.SOUTH);

        JSplitPane right = new JSplitPane(JSplitPane.VERTICAL_SPLIT, runs, preview);
        right.setDividerLocation(RESULTS_HEIGHT);
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, arguments, right);
        split.setDividerLocation(ARGUMENTS_WIDTH);

        JPanel content = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout());
        content.add(top, BorderLayout.NORTH);
        content.add(split, BorderLayout.CENTER);
        setContentPane(content);
        setSize(SIZE);
        setLocationRelativeTo(owner);
    }

    private JPanel createOptions()
    {
        JPanel options = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, 0));
        options.add(new JLabel("Values per type:"));
        options.add(iterations);
        for (JCheckBox option : List.of(edgeCases, nulls, random))
        {
            option.setOpaque(false);
            options.add(option);
        }
        return options;
    }

    private JPanel createSelection()
    {
        JButton oneOfEach = new JButton("One per Outcome");
        oneOfEach.setToolTipText("Puts one run into the test for each path through the branches and kind of outcome");
        oneOfEach.addActionListener(e -> results.includeOneOfEachKind());
        JButton all = new JButton("All");
        all.addActionListener(e -> results.include(true));
        JButton none = new JButton("None");
        none.addActionListener(e -> results.include(false));

        JPanel selection = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        selection.add(new JLabel("Put into the test:"));
        selection.add(oneOfEach);
        selection.add(all);
        selection.add(none);
        selection.add(status);
        return selection;
    }

    /**
     * Sets the method and the values it starts from.
     *
     * @param method the method
     */
    public void setMethod(MethodEntry method)
    {
        this.method = method;
        setTitle("Fuzz and Generate Tests - " + DescriptorParser.extractSimpleName(method.getOwnerName()) + "." + method.getName());
        arguments.setMethod(method);
        preview.suggestNames(method.getOwnerName(), method.getName());
        results.setResults(List.of());
        runBar.setReady(true);
    }

    private void run()
    {
        MethodFuzzer fuzzer;
        try
        {
            ParamSpec receiver = arguments.readReceiver();
            FuzzOptions options = new FuzzOptions((Integer) iterations.getValue(), edgeCases.isSelected(), nulls.isSelected(), random.isSelected());
            fuzzer = new MethodFuzzer(method, receiver, arguments.readParameters(), options);
        }
        catch (ValueParseException | IllegalArgumentException e)
        {
            status.setText(e.getMessage());
            return;
        }

        runBar.saveLimits();
        results.setResults(List.of());
        status.setText("");
        runBar.run(() -> fuzzer.run(runBar::report), fuzzer::stop, runs ->
        {
            results.setResults(runs);
            long failed = runs.stream().filter(result -> !result.getResult().isSuccess()).count();
            status.setText(runs.size() + " of " + fuzzer.getRunCount() + " runs, " + failed + " did not return");
        }, failure -> status.setText("Failed: " + Failures.describe(failure)));
    }

    private void showTest()
    {
        List<TestCase> cases = new ArrayList<>();
        List<String> unusable = new ArrayList<>();
        for (FuzzResult result : results.getIncluded())
        {
            try
            {
                cases.add(TestCase.of(result.getCall(), result.getResult()));
            }
            catch (IllegalArgumentException e)
            {
                unusable.add(e.getMessage());
            }
        }
        preview.setCases(cases);
        if (cases.isEmpty() && !unusable.isEmpty())
        {
            preview.showProblem("There is no test for this: " + unusable.get(0));
        }
    }

    @Override
    public void dispose()
    {
        runBar.stop();
        super.dispose();
    }
}
