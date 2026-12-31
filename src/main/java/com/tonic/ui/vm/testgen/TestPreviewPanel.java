package com.tonic.ui.vm.testgen;

import com.tonic.service.vm.testgen.TestCase;
import com.tonic.service.vm.testgen.TestCaseGenerator;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.JStudioTheme;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.List;
import javax.lang.model.SourceVersion;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

/** Shows the test class generated from some calls, lets the user name it and pick a version of JUnit, and copies or saves it. */
final class TestPreviewPanel extends ThemedJPanel
{

    private static final String TITLE = "Save Test File";
    private static final int NAME_COLUMNS = 22;

    private final JComboBox<TestCaseGenerator.JUnitVersion> versions = new JComboBox<>(TestCaseGenerator.JUnitVersion.values());
    private final JTextField className = new JTextField(NAME_COLUMNS);
    private final JTextField methodName = new JTextField(NAME_COLUMNS);
    private final JTextArea preview = new JTextArea();
    private final JLabel status = new JLabel(" ");
    private final JButton copyButton = new JButton("Copy to Clipboard");
    private final JButton saveButton = new JButton("Save to File...");
    private List<TestCase> cases = List.of();

    TestPreviewPanel()
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout(0, UIConstants.SPACING_SMALL));
        setBorder(BorderFactory.createTitledBorder("Generated Test"));
        preview.setEditable(false);
        preview.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));

        JPanel options = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, 0));
        options.add(versions);
        options.add(new JLabel("Class:"));
        options.add(className);
        options.add(new JLabel("Method:"));
        options.add(methodName);
        add(options, BorderLayout.NORTH);
        add(new JScrollPane(preview), BorderLayout.CENTER);

        JPanel buttons = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.RIGHT, UIConstants.SPACING_SMALL, 0));
        buttons.add(copyButton);
        buttons.add(saveButton);
        JPanel bottom = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        bottom.add(status, BorderLayout.CENTER);
        bottom.add(buttons, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        versions.addActionListener(e -> refresh());
        Typing.onTyped(className, this::refresh);
        Typing.onTyped(methodName, this::refresh);
        copyButton.addActionListener(e -> copy());
        saveButton.addActionListener(e -> save());
        refresh();
    }

    void suggestNames(String targetClass, String targetMethod)
    {
        className.setText(TestCaseGenerator.suggestClassName(targetClass));
        methodName.setText(TestCaseGenerator.suggestMethodName(targetMethod));
    }

    void setCases(List<TestCase> cases)
    {
        this.cases = cases;
        refresh();
    }

    private void refresh()
    {
        if (cases.isEmpty())
        {
            showProblem("Nothing to test yet");
            return;
        }
        if (!SourceVersion.isName(className.getText()) || className.getText().contains(".") || !SourceVersion.isName(methodName.getText()) || methodName.getText().contains("."))
        {
            showProblem("The names of the class and the method have to be Java names");
            return;
        }
        try
        {
            TestCaseGenerator generator = new TestCaseGenerator(ProjectService.getInstance().getCurrentProject().getClassPool());
            TestCaseGenerator.GeneratedTest test = generator.generate(cases, (TestCaseGenerator.JUnitVersion) versions.getSelectedItem(), className.getText(), methodName.getText());
            show(test.getCode(), test.getTestCount() + " tests" + (test.getLeftOut().isEmpty() ? "" : ", " + test.getLeftOut().size() + " runs left out, see the comments"), true);
        }
        catch (IllegalArgumentException e)
        {
            showProblem("Source cannot repeat this: " + e.getMessage());
        }
    }

    void showProblem(String reason)
    {
        show("", reason, false);
    }

    private void show(String code, String message, boolean usable)
    {
        preview.setText(code);
        preview.setCaretPosition(0);
        status.setText(message.lines().findFirst().orElse(" "));
        status.setToolTipText(status.getText());
        copyButton.setEnabled(usable);
        saveButton.setEnabled(usable);
    }

    private void copy()
    {
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(preview.getText()), null);
        status.setText("Copied");
    }

    private void save()
    {
        String code = preview.getText();
        FileExports.saveText(this, TITLE, className.getText() + ".java", "Java files", List.of("java"), chosen -> code, written -> FileExports.showWritten(this, TITLE, written));
    }
}
