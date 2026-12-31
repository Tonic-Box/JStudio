package com.tonic.ui.console;

import com.tonic.service.LogLevel;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JButton;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** The log of JStudio: lines with the time, colored by how serious they are. */
public class ConsolePanel extends ThemedJPanel
{

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final OutputPane output = new OutputPane();

    /** Builds the console and logs a startup line. */
    public ConsolePanel()
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());

        ThemedJPanel toolbar = new ThemedJPanel(BackgroundStyle.SECONDARY, new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY));
        JButton clearButton = new JButton("Clear");
        clearButton.addActionListener(event -> output.clear());
        toolbar.add(clearButton);

        add(toolbar, BorderLayout.NORTH);
        add(new ThemedJScrollPane(output), BorderLayout.CENTER);
        log("JStudio initialized.");
    }

    /**
     * Writes a line; may be called from any thread.
     *
     * @param level how serious it is
     * @param message the text
     */
    public void log(LogLevel level, String message)
    {
        output.append("[" + LocalTime.now().format(TIME) + "] ", JStudioTheme.getTextSecondary());
        output.appendLine(level, String.format("%-7s ", "[" + level + "]") + message);
    }

    /**
     * Writes an info line.
     *
     * @param message the text
     */
    public void log(String message)
    {
        log(LogLevel.INFO, message);
    }

    /**
     * Writes an error line.
     *
     * @param message the text
     */
    public void logError(String message)
    {
        log(LogLevel.ERROR, message);
    }
}
