package com.tonic.ui.vm.dialog.result;

import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.util.DescriptorParser;

import javax.swing.*;
import java.awt.*;

/** A one-row summary of a run: success or failure, return value or exception, time, instruction and call counts, with an expandable stack trace. */
public class SummaryBar extends JPanel
{

    private static final int LONGEST_SUMMARY = 60;

    private final JLabel statusIcon;
    private final JLabel statusLabel;
    private final JLabel returnLabel;
    private final JLabel timeLabel;
    private final JLabel instructionsLabel;
    private final JLabel callsLabel;
    private final JPanel stackTracePanel;
    private final JTextArea stackTraceArea;
    private final JButton expandButton;

    private boolean expanded = false;

    private static Color successBg()
    {
        Color success = JStudioTheme.getSuccess();
        return new Color(success.getRed() / 8, success.getGreen() / 4, success.getBlue() / 8);
    }

    private static Color failureBg()
    {
        Color error = JStudioTheme.getError();
        return new Color(error.getRed() / 4, error.getGreen() / 8, error.getBlue() / 8);
    }

    /** Creates the bar showing no result. */
    public SummaryBar()
    {
        setLayout(new BorderLayout());
        setBackground(JStudioTheme.getBgSecondary());
        setBorder(ThemeStyles.themedInputBorder(8, 10, 8, 10));

        JPanel mainRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 0));
        mainRow.setOpaque(false);

        statusIcon = new JLabel();
        statusIcon.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));

        statusLabel = new JLabel();
        statusLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));

        returnLabel = createInfoLabel();
        timeLabel = createInfoLabel();
        instructionsLabel = createInfoLabel();
        callsLabel = createInfoLabel();

        expandButton = new JButton("Show stack trace");
        expandButton.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
        expandButton.setVisible(false);
        expandButton.addActionListener(e -> toggleStackTrace());

        mainRow.add(statusIcon);
        mainRow.add(statusLabel);
        mainRow.add(createSeparator());
        mainRow.add(returnLabel);
        mainRow.add(createSeparator());
        mainRow.add(timeLabel);
        mainRow.add(createSeparator());
        mainRow.add(instructionsLabel);
        mainRow.add(createSeparator());
        mainRow.add(callsLabel);
        mainRow.add(Box.createHorizontalStrut(10));
        mainRow.add(expandButton);

        add(mainRow, BorderLayout.NORTH);

        stackTracePanel = new JPanel(new BorderLayout());
        stackTracePanel.setOpaque(false);
        stackTracePanel.setVisible(false);
        stackTracePanel.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));

        stackTraceArea = new JTextArea(5, 60);
        stackTraceArea.setEditable(false);
        stackTraceArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        stackTraceArea.setBackground(JStudioTheme.getBgPrimary());
        stackTraceArea.setForeground(JStudioTheme.getError());

        JScrollPane scrollPane = new JScrollPane(stackTraceArea);
        scrollPane.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        stackTracePanel.add(scrollPane, BorderLayout.CENTER);

        add(stackTracePanel, BorderLayout.CENTER);

        showEmpty();
    }

    private JLabel createInfoLabel()
    {
        JLabel label = new JLabel();
        label.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        return label;
    }

    private JSeparator createSeparator()
    {
        JSeparator sep = new JSeparator(SwingConstants.VERTICAL);
        sep.setPreferredSize(new Dimension(1, 16));
        return sep;
    }

    /** Shows the no-result state. */
    public void showEmpty()
    {
        statusIcon.setText("");
        statusLabel.setText("No result yet");
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        returnLabel.setText("");
        timeLabel.setText("");
        instructionsLabel.setText("");
        callsLabel.setText("");
        expandButton.setVisible(false);
        stackTracePanel.setVisible(false);
        expanded = false;
        setBackground(JStudioTheme.getBgSecondary());
    }

    /** Shows the running state. */
    public void showExecuting()
    {
        statusIcon.setText("...");
        statusIcon.setForeground(JStudioTheme.getTextPrimary());
        statusLabel.setText("Executing");
        statusLabel.setForeground(JStudioTheme.getTextPrimary());
        returnLabel.setText("");
        timeLabel.setText("");
        instructionsLabel.setText("");
        callsLabel.setText("");
        expandButton.setVisible(false);
        stackTracePanel.setVisible(false);
        expanded = false;
        setBackground(JStudioTheme.getBgSecondary());
    }

    /**
     * Shows a run's outcome, tinting the bar green or red and offering the stack trace when the run threw.
     *
     * @param result the run's outcome
     */
    public void update(ExecutionResult result)
    {
        if (result.isSuccess())
        {
            statusIcon.setText("\u2713");
            statusIcon.setForeground(JStudioTheme.getSuccess());
            statusLabel.setText("SUCCESS");
            statusLabel.setForeground(JStudioTheme.getSuccess());
            setBackground(successBg());

            showSummary("Return: " + result.getSummary(), " (" + DescriptorParser.formatFieldDescriptor(result.getReturnType()) + ")");
            expandButton.setVisible(false);
            stackTracePanel.setVisible(false);
        }
        else
        {
            statusIcon.setText("\u2717");
            statusIcon.setForeground(JStudioTheme.getError());
            statusLabel.setText("FAILED");
            statusLabel.setForeground(JStudioTheme.getError());
            setBackground(failureBg());

            showSummary(result.getSummary(), "");
            stackTraceArea.setText(result.getFailure());
            stackTraceArea.setCaretPosition(0);
            expandButton.setVisible(result.getThrownClass() != null);
        }

        timeLabel.setText(result.getExecutionTimeMs() + "ms");

        long instructions = result.getInstructionsExecuted();
        if (instructions > 0)
        {
            instructionsLabel.setText(instructions + " instrs");
        }
        else
        {
            instructionsLabel.setText("");
        }

        int callCount = result.getMethodCalls().size();
        if (callCount > 0)
        {
            callsLabel.setText(callCount + (result.isTraceCut() ? "+" : "") + " calls");
        }
        else
        {
            callsLabel.setText("");
        }

        expanded = false;
        stackTracePanel.setVisible(false);
        expandButton.setText("Show stack trace");

        revalidate();
        repaint();
    }

    private void showSummary(String summary, String suffix)
    {
        boolean cut = summary.length() > LONGEST_SUMMARY;
        returnLabel.setText((cut ? summary.substring(0, LONGEST_SUMMARY) + "..." : summary) + suffix);
        returnLabel.setToolTipText(cut ? summary : null);
    }

    private void toggleStackTrace()
    {
        expanded = !expanded;
        stackTracePanel.setVisible(expanded);
        expandButton.setText(expanded ? "Hide stack trace" : "Show stack trace");
        revalidate();
        repaint();
    }
}
