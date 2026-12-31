package com.tonic.ui.run;

import com.tonic.live.AgentListener;
import com.tonic.live.LiveSession;
import com.tonic.live.debug.DebugConnector;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugService;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.service.run.RunService;
import com.tonic.service.run.RunStateService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.service.live.LiveAttachService;
import com.tonic.util.Failures;

import javax.swing.SwingUtilities;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Runs classes of the project in JVMs of their own, which the live tools and the debugger are connected to. */
public final class ProgramRuns
{

    private static final int OLDEST_LIVE_JAVA = 11;
    private static final int FIRST_UTF8_JAVA = 18;
    private static final int CONNECT_SECONDS = 60;
    private static final List<String> CONSOLE_OPTIONS = List.of("-Dsun.stdout.encoding=UTF-8", "-Dsun.stderr.encoding=UTF-8", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8", "-Dstdin.encoding=UTF-8");

    private final MainFrame mainFrame;

    /**
     * Creates the runs of a main window.
     *
     * @param mainFrame the window to ask and show the output in
     */
    public ProgramRuns(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /**
     * Asks how to run a class and runs its main method with the output in the Run tab; unavailable while a live JVM is attached.
     *
     * @param classEntry the class
     */
    public void run(ClassEntryModel classEntry)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null || classEntry == null || !classEntry.hasMainMethod() || isAttached())
        {
            return;
        }
        File besideSource = project.getSourceFile() != null ? project.getSourceFile().getParentFile() : null;
        RunConfigDialog.RunConfig config = RunConfigDialog.show(mainFrame, classEntry.getSimpleName(), besideSource);
        if (config == null)
        {
            return;
        }
        RunConsolePanel console = mainFrame.getSidePanel().openRunConsole();
        Runnable launch = () -> launch(project, classEntry, config, console);
        console.setRerunAction(launch);
        launch.run();
    }

    private boolean isAttached()
    {
        boolean attached = LiveAttachService.getInstance().isAttached();
        if (attached)
        {
            mainFrame.showWarning("Run is unavailable while attached to a live JVM.");
        }
        return attached;
    }

    private void launch(ProjectModel project, ClassEntryModel mainClass, RunConfigDialog.RunConfig config, RunConsolePanel console)
    {
        if (isAttached())
        {
            return;
        }
        console.showStarting();
        LiveNames names = new LiveNames(project);
        Charset input = config.javaFeature >= FIRST_UTF8_JAVA ? StandardCharsets.UTF_8 : Charset.forName(System.getProperty("sun.jnu.encoding", "UTF-8"));
        SwingWorkers.run(() -> start(names, mainClass, config, console), process -> console.setProcess(process, input), failure -> console.onError(Failures.describe(failure)));
    }

    private Process start(LiveNames names, ClassEntryModel mainClass, RunConfigDialog.RunConfig config, RunConsolePanel console)
    {
        Links links = Links.open(config.javaFeature);
        Process process = null;
        try
        {
            List<String> vmOptions = new ArrayList<>(links.vmOptions);
            vmOptions.addAll(config.vmOptions);
            process = RunService.run(names.getProject(), mainClass.getClassName(), config.programArgs, vmOptions, links.environment, config.workingDir, config.javaHome, console);
        }
        finally
        {
            if (process == null)
            {
                links.close();
            }
        }
        if (process != null)
        {
            connect(process, mainClass.getSimpleName(), names, links);
        }
        return process;
    }

    private void connect(Process process, String title, LiveNames names, Links links)
    {
        RunStateService.getInstance().setProcess(process);
        process.onExit().thenAccept(ended ->
        {
            links.close();
            RunStateService.getInstance().clearIf(ended);
            SwingUtilities.invokeLater(() -> ended(names));
        });
        if (links.debugger != null)
        {
            SwingWorkers.run(() ->
            {
                try (DebugConnector.Listening port = links.debugger)
                {
                    return DebugService.getInstance().open(port.accept(CONNECT_SECONDS), title, names);
                }
            }, session -> ConsoleLogService.getInstance().info("The debugger is connected."), failure -> warn(process, "The debugger is not connected: ", failure));
        }
        if (links.agent != null)
        {
            SwingWorkers.run(() ->
            {
                try (AgentListener port = links.agent)
                {
                    return port.accept(String.valueOf(process.pid()), CONNECT_SECONDS);
                }
            }, session -> adopt(session, names), failure -> warn(process, "The live tools are not connected: ", failure));
        }
    }

    private static void warn(Process process, String what, Throwable failure)
    {
        if (process.isAlive())
        {
            ConsoleLogService.getInstance().warn(what + Failures.describe(failure));
        }
    }

    private void adopt(LiveSession session, LiveNames names)
    {
        if (ProjectService.getInstance().getCurrentProject() != names.getProject() || LiveAttachService.getInstance().isAttached())
        {
            session.close();
            return;
        }
        LiveAttachService.getInstance().adoptRunSession(new LiveProject(session, names));
    }

    private void ended(LiveNames names)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null && live.getNames() == names)
        {
            mainFrame.getLiveTools().detach();
        }
    }

    /** What a program is started with so that the live tools and the debugger can reach it. */
    private static final class Links
    {
        private final List<String> vmOptions = new ArrayList<>(CONSOLE_OPTIONS);
        private final Map<String, String> environment = new HashMap<>();
        private DebugConnector.Listening debugger;
        private AgentListener agent;

        private static Links open(int javaFeature)
        {
            Links links = new Links();
            links.openDebugger();
            if (javaFeature > 0 && javaFeature < OLDEST_LIVE_JAVA)
            {
                ConsoleLogService.getInstance().warn("Live tools need Java " + OLDEST_LIVE_JAVA + " or later; the program runs without them.");
            }
            else
            {
                links.openAgent();
            }
            return links;
        }

        private void openDebugger()
        {
            try
            {
                debugger = DebugConnector.listen();
                vmOptions.add(debugger.getVmOption());
            }
            catch (IOException e)
            {
                ConsoleLogService.getInstance().warn("The program runs without the debugger: " + Failures.describe(e));
            }
        }

        private void openAgent()
        {
            try
            {
                String agentJar = LiveAttachService.getInstance().resolveAgentJar().getAbsolutePath();
                agent = AgentListener.open();
                vmOptions.add("-javaagent:" + agentJar + "=port=" + agent.getPort());
                environment.put(LiveProtocol.TOKEN_VARIABLE, agent.getToken().toString());
            }
            catch (IOException e)
            {
                ConsoleLogService.getInstance().warn("The program runs without the live tools: " + Failures.describe(e));
            }
        }

        private void close()
        {
            for (Closeable port : new Closeable[]{debugger, agent})
            {
                try
                {
                    if (port != null)
                    {
                        port.close();
                    }
                }
                catch (IOException e)
                {
                    ConsoleLogService.getInstance().error("A port could not be closed", e);
                }
            }
        }
    }
}
