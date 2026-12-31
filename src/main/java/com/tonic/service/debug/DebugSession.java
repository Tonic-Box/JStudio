package com.tonic.service.debug;

import com.tonic.event.EventBus;
import com.tonic.event.events.DebugSessionEvent;
import com.tonic.model.CodePlace;
import com.tonic.model.Renames;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.live.LiveNames;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.MethodEntry;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** A program under the debugger: what it does now, where it stands and what its variables hold. Every call returns at once; the program moves on a thread of its own, and each change is announced. */
public final class DebugSession
{
    /** What the program does. */
    public enum State
    {
        RUNNING,
        /** On its way to the end of a step. */
        STEPPING,
        PAUSED,
        ENDED
    }

    private static final int IDLE_SECONDS = 10;

    private final DebugTarget target;
    private final LiveNames names;
    private final Executor mover = oneThread();
    private final Executor controls = oneThread();
    @Getter
    private volatile State state = State.RUNNING;
    private volatile Stand stand;
    private DebugStop last;
    private volatile boolean pausing;
    private volatile boolean closing;
    @Getter
    private volatile String ending;
    /** What the program printed until it stopped last, or null when the debugger does not catch it. */
    @Getter
    private volatile String output;
    private final Object breakpointLock = new Object();
    private Set<CodePlace> breakpoints = Set.of();
    private Set<CodePlace> cursor = Set.of();
    /** What was recorded last, or null when nothing was. */
    @Getter
    private volatile Trace trace;
    /** Whether every instruction is recorded. */
    @Getter
    private volatile boolean recording;

    /** Where the program stands still. */
    private static final class Stand
    {
        private final DebugStop.Reason reason;
        private final List<DebugThread> threads;
        private final DebugThread thread;
        private final List<CodePlace> callStack;
        private final List<byte[]> codes = new ArrayList<>();

        private Stand(DebugStop.Reason reason, List<DebugThread> threads, DebugThread thread, DebugTarget target)
        {
            this.reason = reason;
            this.threads = threads;
            this.thread = thread;
            this.callStack = target.getCallStack();
            for (int i = 0; i < callStack.size(); i++)
            {
                codes.add(target.getCode(i));
            }
        }
    }

    DebugSession(DebugTarget target, LiveNames names)
    {
        this.target = target;
        this.names = names;
        target.whenEnded(() -> mover.execute(() -> end("The connection to the program has ended")));
    }

    private static Executor oneThread()
    {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(1, 1, IDLE_SECONDS, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), work ->
        {
            Thread thread = new Thread(work, "jstudio-debugger");
            thread.setDaemon(true);
            return thread;
        });
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    void start(Move first)
    {
        post();
        mover.execute(() -> arrive(() ->
        {
            replaceBreakpoints(BreakpointService.getInstance().getActive());
            return once(first);
        }));
    }

    /**
     * Gives the program behind the session.
     *
     * @return the program
     */
    public DebugTarget getTarget()
    {
        return target;
    }

    /**
     * Tells whether the program stands still.
     *
     * @return true if its variables can be read and it can be moved
     */
    public boolean isPaused()
    {
        return state == State.PAUSED;
    }

    /**
     * Tells whether the session is over.
     *
     * @return true if the program has ended or was let go
     */
    public boolean isEnded()
    {
        return state == State.ENDED;
    }

    /** Lets the program run to the next breakpoint. */
    public void resume()
    {
        move(State.RUNNING, () -> once(Move.RUN));
    }

    /**
     * Lets the program run to one of some instructions, or to a breakpoint on the way.
     *
     * @param places the instructions, under the names of the project
     */
    public void runTo(Collection<CodePlace> places)
    {
        move(State.RUNNING, () ->
        {
            stopAlsoAt(places);
            try
            {
                return once(Move.RUN);
            }
            finally
            {
                stopAlsoAt(List.of());
            }
        });
    }

    private void stopAlsoAt(Collection<CodePlace> places)
    {
        synchronized (breakpointLock)
        {
            cursor = inProgram(places);
            applyBreakpoints();
        }
    }

    /**
     * Steps by one instruction.
     *
     * @param move how to treat calls
     */
    public void step(Move move)
    {
        move(State.STEPPING, () -> once(move));
    }

    /**
     * Steps to the next line of the source, or by one instruction where there is none.
     *
     * @param move how to treat calls
     * @param source gives the lines of the method that has an instruction of the project, or null; it may take its time
     */
    public void step(Move move, Function<CodePlace, StatementLines> source)
    {
        move(State.STEPPING, () ->
        {
            StatementLines lines = linesHere(source);
            return lines == null || pausing ? once(move) : toNextLine(move, lines);
        });
    }

    private StatementLines linesHere(Function<CodePlace, StatementLines> source)
    {
        CodePlace here = last.getPlace() == null ? null : last.getPlace().after(names.toProject());
        return here != null && ProjectCode.isCurrent(names.getProject(), here.getMethod(), target.getCode(0)) ? source.apply(here) : null;
    }

    private void move(State next, Callable<DebugStop> how)
    {
        synchronized (this)
        {
            if (state != State.PAUSED)
            {
                return;
            }
            state = next;
            stand = null;
        }
        pausing = false;
        post();
        CompletableFuture<Void> breakpointsAreSet = CompletableFuture.runAsync(() ->
        {
        }, controls);
        mover.execute(() ->
        {
            breakpointsAreSet.join();
            arrive(how);
        });
    }

    private DebugStop toNextLine(Move move, StatementLines lines) throws InterruptedException
    {
        DebugStop from = last;
        int line = lines.lineAt(from.getPlace().getOffset());
        DebugStop stop = once(move);
        while (stop.getReason() == DebugStop.Reason.STEP && !pausing && isInSameCall(from, stop) && (!lines.isInStatement(stop.getPlace().getOffset()) || lines.lineAt(stop.getPlace().getOffset()) == line))
        {
            last = stop;
            stop = once(move);
        }
        return stop;
    }

    private static boolean isInSameCall(DebugStop from, DebugStop stop)
    {
        return stop.getPlace() != null && stop.getDepth() == from.getDepth() && stop.getPlace().getMethod().equals(from.getPlace().getMethod());
    }

    private DebugStop once(Move move) throws InterruptedException
    {
        Trace into = recording ? trace : null;
        if (into == null)
        {
            return target.go(move);
        }
        int depth = last == null ? 0 : last.getDepth();
        DebugStop stop = record(into);
        while (stop.getReason() == DebugStop.Reason.STEP && !pausing && !into.isFull() && !hasArrived(move, depth, stop))
        {
            stop = record(into);
        }
        boolean cutShort = stop.getReason() == DebugStop.Reason.STEP && !hasArrived(move, depth, stop);
        return cutShort ? new DebugStop(DebugStop.Reason.PAUSE, stop.getPlace(), stop.getDepth()) : stop;
    }

    private DebugStop record(Trace into) throws InterruptedException
    {
        DebugStop stop = target.go(Move.INSTRUCTION);
        if (!stop.isEnd() && stop.getPlace() != null)
        {
            into.add(stop.getPlace(), stop.getDepth(), target.getOperandStack(0).stream().map(Variable::getValue).collect(Collectors.toList()));
        }
        return stop;
    }

    private boolean hasArrived(Move move, int depth, DebugStop stop)
    {
        switch (move)
        {
            case RUN:
                return false;
            case INTO:
                return stop.getDepth() <= depth || names.getProject().isUserClass(stop.getPlace().after(names.toProject()).getMethod().getOwner());
            case OVER:
                return stop.getDepth() <= depth;
            case OUT:
                return stop.getDepth() < depth;
            default:
                return true;
        }
    }

    private void arrive(Callable<DebugStop> how)
    {
        try
        {
            DebugStop stop = how.call();
            output = target.getOutput();
            if (stop.isEnd())
            {
                end(stop.getEnding());
                return;
            }
            last = stop;
            List<DebugThread> threads = target.getThreads();
            stand(new Stand(stop.getReason(), threads, threads.isEmpty() ? null : threads.get(0), target));
        }
        catch (Exception e)
        {
            ConsoleLogService.getInstance().error("The debugger failed", e);
            target.close();
            end("The debugger failed: " + Failures.describe(e));
        }
    }

    private void stand(Stand now)
    {
        synchronized (this)
        {
            if (state == State.ENDED)
            {
                return;
            }
            stand = now;
            state = State.PAUSED;
        }
        post();
    }

    private void end(String how)
    {
        synchronized (this)
        {
            if (state == State.ENDED)
            {
                return;
            }
            stand = null;
            ending = closing ? target.endsWhenClosed() ? "Stopped" : "Disconnected" : how;
            state = State.ENDED;
        }
        post();
    }

    private void post()
    {
        EventBus.getInstance().post(new DebugSessionEvent(this, this));
    }

    /** Stops the running program where it is. */
    public void pause()
    {
        pausing = true;
        controls.execute(target::pause);
    }

    /** Ends the session. A program of JStudio's own VM ends with it; one in another JVM goes on. */
    public void close()
    {
        closing = true;
        controls.execute(target::close);
        mover.execute(() -> end(null));
    }

    /** Tells the debugger that something else replaced code of the program. */
    void codeReplaced()
    {
        controls.execute(target::codeReplaced);
    }

    /**
     * Chooses what a breakpoint stops.
     *
     * @param all true to stop every thread, false for only the one that reached it
     */
    void setSuspendAll(boolean all)
    {
        controls.execute(() -> target.setSuspendAll(all));
    }

    /**
     * Sets where the program stops.
     *
     * @param places the instructions, under the names of the project
     */
    void setBreakpoints(Collection<CodePlace> places)
    {
        controls.execute(() -> replaceBreakpoints(places));
    }

    private void replaceBreakpoints(Collection<CodePlace> places)
    {
        synchronized (breakpointLock)
        {
            breakpoints = inProgram(places);
            applyBreakpoints();
        }
    }

    private Set<CodePlace> inProgram(Collection<CodePlace> places)
    {
        return places.stream().map(place -> place.after(names.toJvm())).collect(Collectors.toSet());
    }

    private void applyBreakpoints()
    {
        Set<CodePlace> all = new HashSet<>(breakpoints);
        all.addAll(cursor);
        if (state != State.ENDED)
        {
            target.setBreakpoints(all);
        }
    }

    /**
     * Says why the program stands still.
     *
     * @return the reason, or null while it runs
     */
    public DebugStop.Reason getReason()
    {
        Stand now = stand;
        return now == null ? null : now.reason;
    }

    /**
     * Lists the threads that stand still.
     *
     * @return the threads, the one that stopped first
     */
    public List<DebugThread> getThreads()
    {
        Stand now = stand;
        return now == null ? List.of() : now.threads;
    }

    /**
     * Gives the thread that is shown and steps.
     *
     * @return the thread, or null while the program runs
     */
    public DebugThread getThread()
    {
        Stand now = stand;
        return now == null ? null : now.thread;
    }

    /**
     * Lists the call stack of the shown thread.
     *
     * @return the activations under the names the project has now, the innermost first
     */
    public List<DebugFrame> getFrames()
    {
        Stand now = stand;
        List<DebugFrame> frames = new ArrayList<>();
        if (now != null)
        {
            Renames toProject = names.toProject();
            now.callStack.forEach(place -> frames.add(new DebugFrame(frames.size(), place.after(toProject), now.codes.get(frames.size()), names.getProject())));
        }
        return frames;
    }

    /**
     * Shows and steps another thread from now on.
     *
     * @param thread one of the threads that stand still
     */
    public void select(DebugThread thread)
    {
        read(() ->
        {
            Stand now = stand;
            target.select(thread.getId());
            Stand next = new Stand(now.reason, now.threads, thread, target);
            last = new DebugStop(now.reason, next.callStack.isEmpty() ? null : next.callStack.get(0), next.callStack.size());
            stand(next);
            return null;
        });
    }

    /**
     * Finds the code an activation runs.
     *
     * @param frame the activation
     * @return the method, or null when its code is not known; cancelled when the program goes on before that
     */
    public CompletableFuture<MethodEntry> methodOf(DebugFrame frame)
    {
        return read(() -> target.getMethod(frame.getIndex()));
    }

    /**
     * Reads the variables of an activation.
     *
     * @param frame the activation
     * @return the variables; cancelled when the program goes on before they are read
     */
    public CompletableFuture<List<Variable>> variablesOf(DebugFrame frame)
    {
        return read(() -> target.getVariables(frame.getIndex()));
    }

    /**
     * Reads the operand stack of an activation.
     *
     * @param frame the activation
     * @return the values, the top first; cancelled when the program goes on before they are read
     */
    public CompletableFuture<List<Variable>> operandsOf(DebugFrame frame)
    {
        return read(() -> target.getOperandStack(frame.getIndex()));
    }

    /**
     * Reads the fields or elements of a value.
     *
     * @param variable the value
     * @return its parts; cancelled when the program goes on before they are read
     */
    public CompletableFuture<List<Variable>> partsOf(Variable variable)
    {
        return read(variable::getParts);
    }

    /**
     * Gives a variable another value.
     *
     * @param variable the variable
     * @param text the value the way Java writes it
     * @return done when it is written; cancelled when the program goes on before that
     */
    public CompletableFuture<Void> assign(Variable variable, String text)
    {
        return read(() ->
        {
            variable.assign(text);
            return null;
        });
    }

    private <T> CompletableFuture<T> read(Supplier<T> reading)
    {
        CompletableFuture<T> result = new CompletableFuture<>();
        Stand asked = stand;
        mover.execute(() ->
        {
            if (asked == null || stand != asked)
            {
                result.cancel(false);
                return;
            }
            try
            {
                result.complete(reading.get());
            }
            catch (RuntimeException e)
            {
                result.completeExceptionally(e);
            }
        });
        return result;
    }

    /**
     * Starts or ends a recording of every instruction the program runs, which makes it run slowly.
     *
     * @param on whether to record; turning it on starts with an empty recording
     */
    public void setRecording(boolean on)
    {
        trace = on ? new Trace(names) : trace;
        recording = on;
    }

    @Override
    public String toString()
    {
        return target.getTitle();
    }
}
