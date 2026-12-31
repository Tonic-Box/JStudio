package com.tonic.ui.dialog;

import com.tonic.ui.MainFrame;
import com.tonic.model.ProjectModel;
import com.tonic.service.MissingClassesException;
import com.tonic.service.NameDeobfuscator;
import com.tonic.service.ProjectService;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MissingClassPolicy;

import javax.swing.*;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.concurrent.ExecutionException;

/** Modal dialog that renames the project's classes, methods and fields to sequential names such as Class1, method1 and field1, logging each rename. */
public class DeobfuscateNamesDialog extends JDialog
{

    private final JCheckBox renameClassesBox;
    private final JCheckBox renameMethodsBox;
    private final JCheckBox renameFieldsBox;
    private final JCheckBox skipJdkBox;
    private final JTextArea logArea;
    private final JButton applyButton;

    /**
     * Creates the dialog with every option checked.
     *
     * @param mainFrame the main window, which owns the dialog
     */
    public DeobfuscateNamesDialog(MainFrame mainFrame)
    {
        super(mainFrame, "Deobfuscate Names", ModalityType.APPLICATION_MODAL);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        JPanel optionsPanel = new JPanel(new GridLayout(0, 1, 5, 5));
        optionsPanel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Options"));

        renameClassesBox = createCheckBox("Rename classes to Class1, Class2, ...", true);
        renameMethodsBox = createCheckBox("Rename methods to method1, method2, ...", true);
        renameFieldsBox = createCheckBox("Rename fields to field1, field2, ...", true);
        skipJdkBox = createCheckBox("Skip JDK/library classes (java/*, javax/*, etc.)", true);

        optionsPanel.add(renameClassesBox);
        optionsPanel.add(renameMethodsBox);
        optionsPanel.add(renameFieldsBox);
        optionsPanel.add(skipJdkBox);

        content.add(optionsPanel, BorderLayout.NORTH);

        logArea = new JTextArea(15, 50);
        logArea.setEditable(false);
        logArea.setFont(JStudioTheme.getCodeFont(11));
        logArea.setBackground(JStudioTheme.getBgSecondary());

        JScrollPane scrollPane = new JScrollPane(logArea);
        scrollPane.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), "Log"));
        content.add(scrollPane, BorderLayout.CENTER);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));

        JButton closeButton = new JButton("Close");
        ThemeStyles.styleButton(closeButton, false);
        closeButton.addActionListener(e -> dispose());

        applyButton = new JButton("Apply");
        ThemeStyles.styleButton(applyButton, true);
        applyButton.addActionListener(e -> applyDeobfuscation(MissingClassPolicy.FAIL));

        buttonPanel.add(closeButton);
        buttonPanel.add(applyButton);
        content.add(buttonPanel, BorderLayout.SOUTH);

        setContentPane(content);
        pack();
        setLocationRelativeTo(mainFrame);
        setMinimumSize(new Dimension(500, 400));
    }

    private JCheckBox createCheckBox(String text, boolean selected)
    {
        JCheckBox box = new JCheckBox(text, selected);
        return box;
    }

    private void applyDeobfuscation(MissingClassPolicy missing)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            log(List.of("ERROR: No project loaded"));
            return;
        }

        applyButton.setEnabled(false);
        logArea.setText("");
        boolean classes = renameClassesBox.isSelected();
        boolean methods = renameMethodsBox.isSelected();
        boolean fields = renameFieldsBox.isSelected();
        boolean skipLibraryPackages = skipJdkBox.isSelected();

        new SwingWorker<NameDeobfuscator.Result, String>()
        {
            @Override
            protected NameDeobfuscator.Result doInBackground()
            {
                publish("Starting deobfuscation...");
                return new NameDeobfuscator(project, classes, methods, fields, skipLibraryPackages, this::publish).apply(missing);
            }

            @Override
            protected void process(List<String> lines)
            {
                log(lines);
            }

            @Override
            protected void done()
            {
                applyButton.setEnabled(true);
                try
                {
                    NameDeobfuscator.Result result = get();
                    log(List.of("", "=== Summary ===", "Classes renamed: " + result.getClasses(), "Methods renamed: " + result.getMethods(), "Fields renamed: " + result.getFields(), "", "Done!"));
                }
                catch (ExecutionException e)
                {
                    log(List.of("ERROR: " + Failures.describe(e.getCause())));
                    if (e.getCause() instanceof MissingClassesException)
                    {
                        MissingClassesPrompt.ask(DeobfuscateNamesDialog.this, project, (MissingClassesException) e.getCause(), DeobfuscateNamesDialog.this::applyDeobfuscation);
                    }
                }
                catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    private void log(List<String> lines)
    {
        logArea.append(String.join("\n", lines) + "\n");
        logArea.setCaretPosition(logArea.getDocument().getLength());
    }
}
