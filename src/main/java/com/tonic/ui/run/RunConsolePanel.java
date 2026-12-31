package com.tonic.ui.run;

import com.tonic.service.run.RunService;
import com.tonic.ui.console.OutputPane;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.util.concurrent.CompletableFuture;

/** The Run tab: shows what a program writes, with its errors in red, sends it what the user types, and stops or runs it again. */
public final class RunConsolePanel extends ThemedJPanel implements RunService.RunOutput
{

    private final OutputPane output = new OutputPane();
    private final JButton terminateButton = new JButton("Terminate", Icons.getIcon("close"));
    private final JButton rerunButton = new JButton("Rerun", Icons.getIcon("run"));
    private final JLabel status = new JLabel("Idle.");
    private final JTextField input = new JTextField();
    private final JButton endInput = new JButton("End Input");

    private Process process;
    private Charset inputCharset;
    private CompletableFuture<Void> lastInput = CompletableFuture.completedFuture(null);
    private Runnable rerunAction;
    private boolean starting;

    /** Creates an idle, empty console with no process and no rerun action. */
    public RunConsolePanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());

        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setOpaque(false);
        JButton clearButton = new JButton("Clear");
        for (JButton button : new JButton[]{terminateButton, rerunButton, clearButton})
        {
            button.setFocusable(false);
            toolbar.add(button);
        }
        ThemedJPanel topBar = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout());
        topBar.add(toolbar, BorderLayout.WEST);
        ThemedJPanel statusWrap = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        status.setForeground(JStudioTheme.getTextSecondary());
        statusWrap.add(status);
        topBar.add(statusWrap, BorderLayout.CENTER);
        add(topBar, BorderLayout.NORTH);
        add(new ThemedJScrollPane(output), BorderLayout.CENTER);
        add(createInputBar(), BorderLayout.SOUTH);

        terminateButton.addActionListener(e -> RunService.terminate(process));
        rerunButton.addActionListener(e ->
        {
            if (process == null && !starting && rerunAction != null)
            {
                rerunAction.run();
            }
        });
        clearButton.addActionListener(e -> output.clear());
        updateButtons();
    }

    private ThemedJPanel createInputBar()
    {
        ThemedJPanel bar = new ThemedJPanel(BackgroundStyle.PRIMARY, new BorderLayout(6, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(3, 6, 3, 6));
        bar.add(new JLabel("Input:"), BorderLayout.WEST);
        bar.add(input, BorderLayout.CENTER);
        bar.add(endInput, BorderLayout.EAST);
        input.setToolTipText("Press Enter to send the line to the program");
        input.addActionListener(event -> sendLine());
        endInput.setToolTipText("Tell the program that there is no more input");
        endInput.addActionListener(event ->
        {
            send(null);
            input.setEnabled(false);
            endInput.setEnabled(false);
        });
        return bar;
    }

    private void sendLine()
    {
        String line = input.getText() + "\n";
        input.setText("");
        output.append(line, JStudioTheme.getAccent());
        send(line.getBytes(inputCharset));
    }

    private void send(byte[] bytes)
    {
        OutputStream to = process.getOutputStream();
        lastInput = lastInput.thenRunAsync(() -> write(to, bytes));
    }

    private void write(OutputStream to, byte[] bytes)
    {
        try
        {
            if (bytes == null)
            {
                to.close();
                return;
            }
            to.write(bytes);
            to.flush();
        }
        catch (IOException e)
        {
            output.append("The program does not take the input: " + Failures.describe(e) + "\n", JStudioTheme.getError());
        }
    }

    /**
     * Sets what the Rerun button runs, enabling the button while no process is live.
     *
     * @param action the relaunch with the same configuration, or null for none
     */
    public void setRerunAction(Runnable action)
    {
        this.rerunAction = action;
        updateButtons();
    }

    /** Shows that a program is being started, during which it cannot be started again. */
    public void showStarting()
    {
        starting = true;
        status.setText("Starting...");
        updateButtons();
    }

    /**
     * Shows a program that was started, which can be terminated and written to while it runs.
     *
     * @param started the program, or null if it could not be started
     * @param charset how the program reads text
     */
    public void setProcess(Process started, Charset charset)
    {
        process = started != null && started.isAlive() ? started : null;
        inputCharset = charset;
        starting = false;
        updateButtons();
    }

    @Override
    public void onStarted(String commandLine)
    {
        output.append("> " + commandLine + "\n", JStudioTheme.getTextSecondary());
        SwingUtilities.invokeLater(() -> status.setText("Running..."));
    }

    @Override
    public void onStdout(String text)
    {
        output.append(text, JStudioTheme.getTextPrimary());
    }

    @Override
    public void onStderr(String text)
    {
        output.append(text, JStudioTheme.getError());
    }

    @Override
    public void onFinished(int exitCode)
    {
        output.append("\nProcess finished with exit code " + exitCode + "\n", exitCode == 0 ? JStudioTheme.getSuccess() : JStudioTheme.getError());
        SwingUtilities.invokeLater(() ->
        {
            process = null;
            updateButtons();
            status.setForeground(exitCode == 0 ? JStudioTheme.getSuccess() : JStudioTheme.getError());
            status.setText("Exited with code " + exitCode);
        });
    }

    @Override
    public void onError(String message)
    {
        output.append(message + "\n", JStudioTheme.getError());
        SwingUtilities.invokeLater(() ->
        {
            process = null;
            starting = false;
            updateButtons();
            status.setForeground(JStudioTheme.getError());
            status.setText("Failed.");
        });
    }

    private void updateButtons()
    {
        boolean running = process != null;
        terminateButton.setEnabled(running);
        input.setEnabled(running);
        endInput.setEnabled(running);
        rerunButton.setEnabled(!running && !starting && rerunAction != null);
        status.setForeground(running ? JStudioTheme.getTextSecondary() : status.getForeground());
    }
}
