package com.tonic.ui.live;

import com.tonic.service.live.LiveAttachService;
import com.tonic.event.EventBus;
import com.tonic.event.events.LiveSessionEvent;
import com.tonic.event.events.ScanSeedEvent;
import com.tonic.live.Deadlocks;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.ContentionEdge;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugService;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.component.ToolWindowPane;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.ui.editor.ViewMode;
import com.tonic.ui.live.eval.LiveScratchPadDialog;
import com.tonic.ui.live.profiler.LiveProfilerPanel;
import com.tonic.ui.live.recorder.LiveRecorderPanel;
import com.tonic.ui.live.recorder.jfr.JfrAnalysisWindow;
import com.tonic.ui.live.scanner.LiveValueScannerPanel;
import com.tonic.ui.live.threads.LiveThreadsPanel;
import com.tonic.ui.live.trace.LiveTracePanel;
import com.tonic.ui.live.trace.TraceActions;
import com.tonic.util.Failures;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** What a main window offers for the attached JVM. */
public final class LiveTools
{

    private static final String THREADS = "Threads";
    private static final String TRACE = "Traced Calls";
    private static final String PROFILER = "Profiler";
    private static final String SCANNER = "Value Scanner";
    private static final String RECORDER = "Recorder";

    private final MainFrame mainFrame;
    private final ToolWindowPane toolWindow;
    private final LiveRecorderPanel recorder;
    private final TraceActions traceActions;
    private LiveTracePanel trace;
    private LiveCaptureService capture;
    private LiveValueScannerPanel scanner;
    private LiveScratchPadDialog scratchPad;
    private JfrAnalysisWindow recordingAnalysis;

    /**
     * Creates the tools, which show themselves once a JVM is attached.
     *
     * @param mainFrame the window
     * @param toolWindow where the tools are shown
     */
    public LiveTools(MainFrame mainFrame, ToolWindowPane toolWindow)
    {
        this.mainFrame = mainFrame;
        this.toolWindow = toolWindow;
        this.recorder = new LiveRecorderPanel(this);
        this.traceActions = new TraceActions(mainFrame, this::showTrace);
        LiveAttachService.getInstance().setOnConnectionLost(() -> detach(LiveAttachService.getInstance().isRunSession() ? "The program has ended." : "Lost the connection to the live JVM; detached."));
        EventBus.getInstance().register(LiveSessionEvent.class, this::attachedChanged);
        EventBus.getInstance().register(ScanSeedEvent.class, this::scanFor);
    }

    private void attachedChanged(LiveSessionEvent event)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        closeSessionTools();
        if (live != null)
        {
            showTools(live);
        }
    }

    private void showTools(LiveProject live)
    {
        capture = new LiveCaptureService(live);
        capture.setArmed(true);
        scanner = new LiveValueScannerPanel(mainFrame, live);
        toolWindow.addTool(THREADS, new LiveThreadsPanel(live, this));
        trace = new LiveTracePanel(live, traceActions, mainFrame.getNavigation()::open);
        mainFrame.getSidePanel().addTab(TRACE, trace);
        toolWindow.addTool(PROFILER, new LiveProfilerPanel(live.getSession()));
        toolWindow.addTool(SCANNER, scanner);
        recorder.setLive(live);
        if (live.getSession().supportsJfr())
        {
            toolWindow.addTool(RECORDER, recorder);
        }
    }

    /** Opens the calls of the traced methods, or brings them forward. */
    public void showTrace()
    {
        if (trace != null)
        {
            trace.updateStatus();
            mainFrame.getSidePanel().openTab(TRACE);
        }
    }

    /** Takes away what belongs to the session that was attached; recordings and traced calls stay. */
    private void closeSessionTools()
    {
        if (capture != null)
        {
            capture.dispose();
            capture = null;
        }
        if (scratchPad != null)
        {
            scratchPad.dispose();
            scratchPad = null;
        }
        scanner = null;
        List.of(THREADS, PROFILER, SCANNER).forEach(toolWindow::removeTool);
        if (trace != null && !trace.end())
        {
            mainFrame.getSidePanel().closeTab(TRACE);
        }
        recorder.setLive(null);
        if (!recorder.hasRecordings())
        {
            toolWindow.removeTool(RECORDER);
        }
        mainFrame.getEditorPanel().leaveLiveViews();
    }

    private void scanFor(ScanSeedEvent event)
    {
        if (scanner != null)
        {
            toolWindow.select(SCANNER);
            scanner.seed(event.getValueType(), event.getValue(), event.getPackageFilter());
        }
    }

    /** @return what starts and stops to trace methods of the attached JVM */
    public TraceActions getTraceActions()
    {
        return traceActions;
    }

    /** Opens the Attach to Live JVM dialog, where attaching replaces the project with the target's loaded classes. */
    public void showAttachDialog()
    {
        new LiveAttachDialog(mainFrame).setVisible(true);
    }

    /** Disconnects the debugger and detaches from the live JVM, keeping the classes that were read. */
    public void detach()
    {
        detach("Detached from live JVM.");
    }

    private void detach(String message)
    {
        DebugService.getInstance().disconnect();
        if (LiveAttachService.getInstance().isAttached())
        {
            LiveAttachService.getInstance().detach();
            ConsoleLogService.getInstance().info(message);
        }
    }

    /**
     * Reports whether classes are added to the project as the attached JVM loads them.
     *
     * @return true while they are
     */
    public boolean isCapturing()
    {
        return capture != null && capture.isArmed();
    }

    /**
     * Sets whether classes are added to the project as the attached JVM loads them.
     *
     * @param on whether to add them
     */
    public void setCapturing(boolean on)
    {
        withLive(live -> capture.setArmed(on));
    }

    /** Adds the classes to the project that the attached JVM has loaded and the project does not have. */
    public void addLoadedClasses()
    {
        withLive(live -> BackgroundTask.startCancellable("Reading loaded classes", live::addLoaded, count -> mainFrame.showInfo(count == 0 ? "The project has every class the JVM has loaded." : count + " classes were added to the project."), failure -> mainFrame.showWarning("The loaded classes could not be read: " + Failures.describe(failure))));
    }

    /** Shows which threads of the attached JVM wait for one another. */
    public void findDeadlocks()
    {
        withLive(live -> BackgroundTask.start("Looking for deadlocks", progress -> describeWaiting(live.getSession()), mainFrame::showInfo, failure -> mainFrame.showWarning("Looking for deadlocks failed: " + Failures.describe(failure))));
    }

    private static String describeWaiting(LiveSession session) throws IOException
    {
        List<ContentionEdge> waiting = session.getContention();
        List<List<ContentionEdge>> cycles = Deadlocks.find(waiting);
        if (cycles.isEmpty())
        {
            return "No deadlocks. Threads waiting for a lock right now: " + waiting.size() + ".";
        }
        StringBuilder text = new StringBuilder("Deadlocks: " + cycles.size() + "\n");
        for (int i = 0; i < cycles.size(); i++)
        {
            text.append("\nDeadlock ").append(i + 1).append(":\n");
            cycles.get(i).forEach(edge -> text.append("  ").append(edge).append('\n'));
        }
        return text.toString();
    }

    /** Makes the class of the front tab run in the attached JVM as it is in the project. */
    public void patchClass()
    {
        withLive(live ->
        {
            ClassEntryModel shown = mainFrame.getEditorPanel().getCurrentClass();
            String name = shown.getClassName().replace('/', '.');
            BackgroundTask.start("Patching " + shown.getSimpleName(), progress -> live.redefine(List.of(shown.getClassFile()), Map.of()), patched -> ConsoleLogService.getInstance().info(name + " now runs as it is in the project."), failure -> mainFrame.showWarning(name + " could not be patched: " + Failures.describe(failure)));
        });
    }

    /** Opens the scratch pad that compiles Java and runs it inside the attached JVM. */
    public void showScratchPad()
    {
        withLive(live ->
        {
            if (scratchPad == null)
            {
                scratchPad = new LiveScratchPadDialog(mainFrame, live);
            }
            ClassEntryModel shown = mainFrame.getEditorPanel().getCurrentClass();
            if (shown != null)
            {
                scratchPad.setContextClass(shown.getClassName());
            }
            scratchPad.setVisible(true);
            scratchPad.toFront();
        });
    }

    /**
     * Opens a Flight Recorder recording in the analysis window.
     *
     * @param recording the file
     * @param toProject leads from the names in the recording to those of the project
     */
    public void showRecording(File recording, Renames toProject)
    {
        if (recordingAnalysis == null)
        {
            recordingAnalysis = new JfrAnalysisWindow(mainFrame);
        }
        recordingAnalysis.load(recording, toProject);
        recordingAnalysis.setVisible(true);
        recordingAnalysis.toFront();
    }

    /**
     * Opens the source of a method that a stack frame names. A frame does not tell which of the methods of one name it means.
     *
     * @param classInJvm the internal name of its class in the JVM
     * @param methodInJvm its name in the JVM
     */
    public void openFrame(String classInJvm, String methodInJvm)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null)
        {
            openMethod(live.getNames().toProject().classAfter(classInJvm), live.getNames().methodInProject(classInJvm, methodInJvm), "");
        }
    }

    /**
     * Opens the source of a method.
     *
     * @param className the internal name of its class in the project
     * @param method its name in the project
     * @param descriptor its descriptor, or empty for the first method of that name
     */
    public void openMethod(String className, String method, String descriptor)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        ClassEntryModel entry = project == null ? null : project.getClass(className);
        if (entry == null)
        {
            mainFrame.showWarning(className.replace('/', '.') + " is not in the project.");
            return;
        }
        mainFrame.getEditorPanel().navigateToMethod(entry, method, descriptor, ViewMode.SOURCE);
    }

    private void withLive(Consumer<LiveProject> action)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live == null)
        {
            mainFrame.showWarning("Attach to a live JVM first (Attach -> Attach to Live JVM).");
            return;
        }
        action.accept(live);
    }
}
