package com.tonic.ui;

import com.tonic.cli.HeadlessRunner;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.theme.ThemeManager;
import com.tonic.ui.update.UpdateManager;
import java.awt.EventQueue;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** The JStudio entry point: runs the headless CLI when given --cli, otherwise starts the Swing workbench. */
public class JStudio
{

    public static final String APP_NAME = "JStudio";
    public static final String APP_VERSION = "26.0.0";

    private static final int LONGEST_TRACE = 60;

    /**
     * Runs the headless CLI when --cli is present, otherwise opens the main window on the event thread; -dev disables the startup update check.
     *
     * @param args the command line; the first remaining argument, if any, is a file to open
     */
    public static void main(String[] args)
    {
        List<String> arguments = new ArrayList<>(List.of(args));
        if (arguments.removeAll(List.of("--cli")))
        {
            HeadlessRunner.main(arguments.toArray(new String[0]));
            return;
        }

        System.setProperty("sun.java2d.d3d", "false");
        System.setProperty("sun.java2d.noddraw", "true");
        System.setProperty("awt.useSystemAAFontSettings", "on");
        System.setProperty("swing.aatext", "true");
        Thread.setDefaultUncaughtExceptionHandler(JStudio::report);

        if (arguments.removeAll(List.of("-dev")))
        {
            UpdateManager.disableStartupCheck();
        }
        EventQueue.invokeLater(() -> start(arguments));
    }

    private static void start(List<String> files)
    {
        try
        {
            ThemeManager.getInstance().install();
            MainFrame frame = new MainFrame();
            frame.setVisible(true);
            if (!files.isEmpty())
            {
                frame.getProjectLifecycle().openFile(files.get(0));
            }
        }
        catch (RuntimeException | Error e)
        {
            e.printStackTrace();
            System.exit(1);
        }
    }

    private static void report(Thread thread, Throwable failure)
    {
        StringWriter trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace, true));
        String details = trace.toString().lines().limit(LONGEST_TRACE).collect(Collectors.joining("\n"));
        System.err.println("Exception in thread \"" + thread.getName() + "\" " + details);
        ConsoleLogService.getInstance().error("Something went wrong inside JStudio: " + details);
    }
}
