package com.tonic.ui.vm.dialog.result;

import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.JStudioTheme;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;

/** Shows what a run printed: its standard output, and below it its standard error if there is any. */
public class ConsoleOutputPanel extends ThemedJPanel
{

    private static final String TITLE = "Export Console Output";

    private final JTextArea output = createArea();
    private final JTextArea errors = createArea();
    private final JScrollPane errorScroll = new JScrollPane(errors);
    private final JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(output), errorScroll);
    private final JButton exportButton = new JButton("Export...");
    private final JLabel lines = new JLabel();

    /** Creates the panel showing no output. */
    public ConsoleOutputPanel()
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());
        exportButton.addActionListener(e -> export());
        JPanel toolbar = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_MEDIUM, UIConstants.SPACING_TINY));
        toolbar.add(exportButton);
        toolbar.add(lines);
        add(toolbar, BorderLayout.NORTH);
        errors.setForeground(JStudioTheme.getError());
        errorScroll.setBorder(BorderFactory.createTitledBorder("Standard error"));
        split.setResizeWeight(0.5);
        add(split, BorderLayout.CENTER);
        clear();
    }

    private static JTextArea createArea()
    {
        JTextArea area = new JTextArea();
        area.setEditable(false);
        area.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));
        return area;
    }

    /** Shows that nothing was printed. */
    public void clear()
    {
        update("", "");
    }

    /**
     * Shows what a run printed.
     *
     * @param standardOutput the text on its standard output
     * @param standardError the text on its standard error
     */
    public void update(String standardOutput, String standardError)
    {
        output.setText(standardOutput);
        output.setCaretPosition(0);
        errors.setText(standardError);
        errors.setCaretPosition(0);
        errorScroll.setVisible(!standardError.isEmpty());
        split.resetToPreferredSizes();
        boolean printed = !standardOutput.isEmpty() || !standardError.isEmpty();
        exportButton.setEnabled(printed);
        lines.setText(printed ? standardOutput.lines().count() + standardError.lines().count() + " lines" : "The method printed nothing");
    }

    private void export()
    {
        String text = output.getText() + errors.getText();
        FileExports.saveText(this, TITLE, "console_output.txt", "Text files", List.of("txt"), chosen -> text, written -> FileExports.showWritten(this, TITLE, written));
    }
}
