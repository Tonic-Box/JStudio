package com.tonic.service.debug;

import com.sun.jdi.VirtualMachine;
import com.tonic.event.EventBus;
import com.tonic.event.events.DebugFrameShownEvent;
import com.tonic.event.events.DebugSessionEvent;
import com.tonic.event.events.LiveCodeReplacedEvent;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.live.LiveNames;
import com.tonic.util.Settings;
import lombok.Getter;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/** The debugging sessions that are open. */
public final class DebugService
{
    private static final DebugService INSTANCE = new DebugService();

    private final List<DebugSession> sessions = new CopyOnWriteArrayList<>();
    private volatile DebugSession current;
    /** The activation of the current session that is shown, or null. */
    @Getter
    private DebugFrame shownFrame;
    /** The variables of the shown activation. */
    @Getter
    private List<Variable> shownVariables = List.of();

    private DebugService()
    {
        EventBus.getInstance().register(ProjectLoadedEvent.class, event -> closeAll());
        EventBus.getInstance().register(LiveCodeReplacedEvent.class, event -> sessions.forEach(DebugSession::codeReplaced));
    }

    /**
     * Returns the shared instance.
     *
     * @return the service
     */
    public static DebugService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Starts a session. Sessions that have ended give way to it.
     *
     * @param target the program
     * @param names the names it was started with
     * @param first the first move, such as one instruction to stop right at the start
     * @return the session, which has set the breakpoints of the project
     */
    public DebugSession open(DebugTarget target, LiveNames names, Move first)
    {
        DebugSession session = new DebugSession(target, names);
        sessions.removeIf(DebugSession::isEnded);
        sessions.add(session);
        current = session;
        session.start(first);
        return session;
    }

    /**
     * Debugs another JVM, which goes on running until it reaches a breakpoint.
     *
     * @param jvm the connection to it
     * @param title a short name for the window
     * @param names the names its classes were started with
     * @return the session
     */
    public DebugSession open(VirtualMachine jvm, String title, LiveNames names)
    {
        try
        {
            return open(new JvmTarget(jvm, title, names, Settings.getInstance().isDebuggerSuspendAll()), names, Move.RUN);
        }
        catch (RuntimeException e)
        {
            jvm.dispose();
            throw e;
        }
    }

    /**
     * Gives the session that is shown and that the commands act on.
     *
     * @return the session, or null when none was started
     */
    public DebugSession getCurrent()
    {
        return current;
    }

    /**
     * Shows another session.
     *
     * @param session one of the sessions
     */
    public void setCurrent(DebugSession session)
    {
        current = session;
        EventBus.getInstance().post(new DebugSessionEvent(this, session));
    }

    /**
     * Gives the session that is shown while its program stands still.
     *
     * @return the session, or null
     */
    public DebugSession getPaused()
    {
        DebugSession session = current;
        return session != null && session.isPaused() ? session : null;
    }

    /**
     * Makes an activation the one whose values the editors show; call on the event thread.
     *
     * @param frame an activation of the current session, or null for none
     * @param variables its variables
     */
    public void show(DebugFrame frame, List<Variable> variables)
    {
        shownFrame = frame;
        shownVariables = variables;
        EventBus.getInstance().post(new DebugFrameShownEvent(this));
    }

    /**
     * Lists the sessions.
     *
     * @return the sessions in the order they were opened, with those that ended last still among them
     */
    public List<DebugSession> getSessions()
    {
        return List.copyOf(sessions);
    }

    private void closeAll()
    {
        sessions.forEach(DebugSession::close);
        sessions.clear();
        current = null;
        show(null, List.of());
    }

    /** Lets go of every JVM that is debugged. */
    public void disconnect()
    {
        sessions.stream().filter(session -> session.getTarget() instanceof JvmTarget).forEach(DebugSession::close);
    }

    void breakpointsChanged()
    {
        sessions.forEach(session -> session.setBreakpoints(BreakpointService.getInstance().getActive()));
    }

    List<JvmTarget> getJvms()
    {
        return sessions.stream().filter(session -> !session.isEnded()).map(DebugSession::getTarget).filter(JvmTarget.class::isInstance).map(JvmTarget.class::cast).collect(Collectors.toList());
    }

    /**
     * Chooses what a breakpoint stops in a JVM and remembers it.
     *
     * @param all true to stop every thread, false for only the one that reached it
     */
    public void setSuspendAll(boolean all)
    {
        Settings.getInstance().setDebuggerSuspendAll(all);
        sessions.forEach(session -> session.setSuspendAll(all));
    }
}
