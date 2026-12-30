package com.tonic.ui.vm.debugger;

import com.tonic.yabr.analysis.execution.debug.DebugSession;
import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Outcome;
import com.tonic.yabr.analysis.frame.FrameException;
import com.tonic.yabr.exception.MissingClassException;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.vm.VmInstance;
import com.tonic.ui.vm.model.ValueKind;
import com.tonic.util.DescriptorParser;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import javax.swing.Timer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/** A debug session over one method run in a VM, with stepping, animated resume, breakpoints and value editing, reported to listeners. */
public class VMDebugSession
{

    /** Receives the events of a debug session. */
    public interface DebugListener
    {
        /**
         * Called after each step or edit with the new paused state.
         *
         * @param state the paused state
         */
        void onStateChanged(DebugStateModel state);

        /** Called when the session starts. */
        void onSessionStarted();

        /**
         * Called when the session stops, by the user, on completion or on an error.
         *
         * @param reason why it stopped, including the return value or exception where known
         */
        void onSessionStopped(String reason);

        /**
         * Called when execution pauses at a breakpoint.
         *
         * @param location where the breakpoint is
         */
        void onBreakpointHit(String location);

        /**
         * Called when an operation fails or is not allowed in the current state.
         *
         * @param message what went wrong
         */
        void onError(String message);
    }

    private int stepDelayMs = 300;

    private final List<DebugListener> listeners = new CopyOnWriteArrayList<>();
    private final Set<Breakpoint> breakpoints = new LinkedHashSet<>();
    @Getter
    private VmInstance machine;
    private DebugSession yabrSession;
    private long startCount;
    @Getter
    private MethodEntry currentMethod;
    @Getter
    private DebugStateModel lastState;
    @Getter
    private boolean started;
    private Timer animationTimer;

    /** A place execution stops at, named so that it can be set in any VM. */
    @RequiredArgsConstructor
    @EqualsAndHashCode
    private static final class Breakpoint
    {
        private final String className;
        private final String methodName;
        private final String descriptor;
        private final int pc;
    }

    /**
     * Starts debugging a method, paused before its first instruction or at a breakpoint its class initializer reaches.
     *
     * @param machine the VM to run in, used by no other session
     * @param method the method to run, looked up by name in the VM's class pool
     * @param args the arguments, the receiver first for an instance method, as host values or objects of the VM
     * @throws IllegalStateException if the session has already started
     * @throws IllegalArgumentException if the VM does not have the method, the method has no code, or an argument cannot be passed
     */
    public void start(VmInstance machine, MethodEntry method, Object... args)
    {
        if (started)
        {
            throw new IllegalStateException("Session already started");
        }
        MethodEntry target = machine.requireMethod(method.getOwnerName(), method.getName(), method.getDesc());
        if (target.getCodeAttribute() == null)
        {
            throw new IllegalArgumentException("Method has no code (abstract or native): " + target.getName());
        }

        this.machine = machine;
        this.currentMethod = target;
        this.yabrSession = machine.startDebugSession(target, args);
        this.startCount = machine.getVm().getInstructionCount();
        for (Breakpoint breakpoint : breakpoints)
        {
            applyBreakpoint(breakpoint);
        }
        started = true;

        notifySessionStarted();
        run("Start", () -> yabrSession.runTo(target, 0));
    }

    /** Stops the animation and the session and notifies listeners; does nothing if the session has not started. */
    public void stop()
    {
        stopAnimation();

        if (!started)
        {
            return;
        }

        yabrSession.stop();
        started = false;
        notifySessionStopped("User stopped session");
    }

    /** Executes one instruction, entering any called method; notifies listeners of the new state, or that the session stopped if execution finished. */
    public void stepInto()
    {
        if (canStep())
        {
            run("Step Into", yabrSession::stepInto);
        }
    }

    /** Executes one instruction, running any called method to completion; notifies listeners of the new state, or that the session stopped if execution finished. */
    public void stepOver()
    {
        if (canStep())
        {
            run("Step Over", yabrSession::stepOver);
        }
    }

    /** Runs until the current method returns; notifies listeners of the new state, or that the session stopped if execution finished. */
    public void stepOut()
    {
        if (canStep())
        {
            run("Step Out", yabrSession::stepOut);
        }
    }

    /** Steps into repeatedly on a timer, at the animation delay, until a breakpoint is reached, execution finishes or the animation is stopped. */
    public void resumeAnimated()
    {
        if (!canStep())
        {
            return;
        }

        stopAnimation();
        animationTimer = new Timer(stepDelayMs, e -> run("Resume", yabrSession::stepInto));
        animationTimer.start();
    }

    private void run(String action, Supplier<Outcome> step)
    {
        Outcome outcome;
        try
        {
            outcome = step.get();
        }
        catch (RuntimeException e)
        {
            notifyError(action + " failed: " + e.getMessage());
            handleExecutionError(e);
            return;
        }

        switch (outcome.getStatus())
        {
            case PAUSED:
                updateState();
                reportBreakpoint();
                return;
            case INSTRUCTION_LIMIT:
            case INTERRUPTED:
                stopAnimation();
                updateState();
                notifyError(action + ": " + machine.failureOf(outcome) + "; step or resume to go on");
                return;
            default:
                finish(outcome);
        }
    }

    private void reportBreakpoint()
    {
        FrameView frame = yabrSession.getCallStack().get(0);
        MethodEntry method = frame.getMethod();
        if (breakpoints.contains(new Breakpoint(method.getOwnerName(), method.getName(), method.getDesc(), frame.getOffset())))
        {
            stopAnimation();
            notifyBreakpointHit(method.getOwnerName() + "." + method.getName() + " @ " + frame.getOffset());
        }
    }

    private void finish(Outcome outcome)
    {
        stopAnimation();
        yabrSession.stop();
        started = false;
        String reason = "Execution completed";
        String failure = machine.failureOf(outcome);
        String returned = describeReturnValue();
        if (failure != null)
        {
            reason = outcome.getException() != null ? "Exception: " + failure : "Execution stopped: " + failure;
        }
        else if (returned != null)
        {
            Object value = outcome.getValue();
            String type = value instanceof ObjectInstance ? ((ObjectInstance) value).getClassName().replace('/', '.')
                    : DescriptorParser.formatFieldDescriptor(DescriptorParser.returnDescriptor(currentMethod.getDesc()));
            reason = "Execution completed - Return: " + returned + " (" + type + ")";
        }
        notifySessionStopped(reason);
    }

    /**
     * Returns how the debugged method ended.
     *
     * @return the outcome, or null while the method has not finished
     */
    public Outcome getResult()
    {
        Outcome outcome = yabrSession != null ? yabrSession.getOutcome() : null;
        return outcome != null && (outcome.isFinished() || outcome.getStatus() == Outcome.Status.EXITED || outcome.getStatus() == Outcome.Status.DEADLOCK) ? outcome : null;
    }

    /**
     * Formats what the debugged method returned.
     *
     * @return the value as text, or null if the method is void or did not return
     */
    public String describeReturnValue()
    {
        Outcome outcome = getResult();
        if (outcome == null || outcome.getStatus() != Outcome.Status.RETURNED || currentMethod.getDesc().endsWith(")V"))
        {
            return null;
        }
        return machine.describe(outcome.getValue());
    }

    /**
     * Counts the instructions run since the session started.
     *
     * @return the count, 0 if the session was never started
     */
    public long getInstructionsExecuted()
    {
        return machine != null ? machine.getVm().getInstructionCount() - startCount : 0;
    }

    /** Stops the animated resume, if running. */
    public void stopAnimation()
    {
        if (animationTimer != null)
        {
            animationTimer.stop();
            animationTimer = null;
        }
    }

    /**
     * Returns whether an animated resume is running.
     *
     * @return true if the animation timer is running
     */
    public boolean isAnimating()
    {
        return animationTimer != null && animationTimer.isRunning();
    }

    /**
     * Sets the delay between animated steps, applied at once to a running animation.
     *
     * @param delayMs the delay in milliseconds
     */
    public void setAnimationDelay(int delayMs)
    {
        this.stepDelayMs = delayMs;
        if (animationTimer != null && animationTimer.isRunning())
        {
            animationTimer.setDelay(delayMs);
        }
    }

    private void handleExecutionError(RuntimeException error)
    {
        stopAnimation();

        StringBuilder details = new StringBuilder("Execution error: ").append(error.getMessage());
        details.append("\n  Instructions executed: ").append(getInstructionsExecuted());
        List<FrameView> callStack = yabrSession.getCallStack();
        for (int i = 0; i < Math.min(callStack.size(), 10); i++)
        {
            details.append("\n    ").append(i).append(": ").append(callStack.get(i));
        }
        if (callStack.size() > 10)
        {
            details.append("\n    ... and ").append(callStack.size() - 10).append(" more frames");
        }
        ConsoleLogService.getInstance().error("Execution error in debug session", error);

        yabrSession.stop();
        started = false;
        notifySessionStopped(details.toString());
    }

    /**
     * Runs until execution reaches a bytecode offset in the current method; notifies listeners of the new state, or that the session stopped if execution finished first.
     *
     * @param pc the bytecode offset to stop at
     */
    public void runToCursor(int pc)
    {
        if (canStep())
        {
            MethodEntry method = yabrSession.getCallStack().get(0).getMethod();
            run("Run to cursor", () -> yabrSession.runTo(method, pc));
        }
    }

    /**
     * Adds a breakpoint; it is kept across sessions and applied to every session this one starts.
     *
     * @param className the internal name of the method's class
     * @param methodName the method's name
     * @param descriptor the method's descriptor
     * @param pc the bytecode offset
     */
    public void addBreakpoint(String className, String methodName, String descriptor, int pc)
    {
        Breakpoint breakpoint = new Breakpoint(className, methodName, descriptor, pc);
        if (breakpoints.add(breakpoint) && yabrSession != null)
        {
            applyBreakpoint(breakpoint);
        }
    }

    private void applyBreakpoint(Breakpoint breakpoint)
    {
        MethodEntry method = machine.findMethod(breakpoint.className, breakpoint.methodName, breakpoint.descriptor);
        if (method != null)
        {
            yabrSession.addBreakpoint(method, breakpoint.pc);
        }
    }

    /**
     * Removes a breakpoint from this and any running session.
     *
     * @param className the internal name of the method's class
     * @param methodName the method's name
     * @param descriptor the method's descriptor
     * @param pc the bytecode offset
     */
    public void removeBreakpoint(String className, String methodName, String descriptor, int pc)
    {
        Breakpoint breakpoint = new Breakpoint(className, methodName, descriptor, pc);
        if (breakpoints.remove(breakpoint) && yabrSession != null)
        {
            MethodEntry method = machine.findMethod(className, methodName, descriptor);
            if (method != null)
            {
                yabrSession.removeBreakpoint(method, pc);
            }
        }
    }

    /**
     * Lists the breakpoint offsets set in one method.
     *
     * @param className the internal name of the method's class
     * @param methodName the method's name
     * @param descriptor the method's descriptor
     * @return the bytecode offsets, in the order they were added
     */
    public Set<Integer> getBreakpointPcs(String className, String methodName, String descriptor)
    {
        Set<Integer> pcs = new LinkedHashSet<>();
        for (Breakpoint breakpoint : breakpoints)
        {
            if (breakpoint.className.equals(className) && breakpoint.methodName.equals(methodName) && breakpoint.descriptor.equals(descriptor))
            {
                pcs.add(breakpoint.pc);
            }
        }
        return pcs;
    }

    /**
     * Returns whether the session is started and paused.
     *
     * @return true if paused
     */
    public boolean isPaused()
    {
        return started && yabrSession != null && yabrSession.isPaused();
    }

    /**
     * Returns whether the last run ended or was stopped.
     *
     * @return true if it stopped, false if it is running or was never started
     */
    public boolean isStopped()
    {
        return yabrSession != null && !started;
    }

    /**
     * Changes a local variable in the current frame while paused and not animating; failures are reported to listeners.
     *
     * @param slot the local variable slot
     * @param value the new value: a boxed primitive, an object of the VM or null
     * @return true if the value was set
     */
    public boolean setLocalValue(int slot, Object value)
    {
        if (!isPaused())
        {
            notifyError("Cannot edit values: debugger not paused");
            return false;
        }
        if (isAnimating())
        {
            notifyError("Cannot edit values: animation in progress");
            return false;
        }
        try
        {
            FrameView frame = yabrSession.getCallStack().get(0);
            frame.setLocal(slot, frame.getLocalTypes().get(slot), value);
            updateState();
            return true;
        }
        catch (Exception e)
        {
            notifyError("Failed to set local value: " + e.getMessage());
            return false;
        }
    }

    /**
     * Changes an operand stack value in the current frame while paused and not animating; failures are reported to listeners.
     *
     * @param index the position on the operand stack
     * @param value the new value: a boxed primitive, an object of the VM or null
     * @return true if the value was set
     */
    public boolean setStackValue(int index, Object value)
    {
        if (!isPaused())
        {
            notifyError("Cannot edit values: debugger not paused");
            return false;
        }
        if (isAnimating())
        {
            notifyError("Cannot edit values: animation in progress");
            return false;
        }
        try
        {
            yabrSession.getCallStack().get(0).setOperand(index, value);
            updateState();
            return true;
        }
        catch (Exception e)
        {
            notifyError("Failed to set stack value: " + e.getMessage());
            return false;
        }
    }

    /**
     * Changes a field of a heap object while paused and not animating; failures are reported to listeners.
     *
     * @param obj the object, or null to fail
     * @param owner the internal name of the class declaring the field
     * @param name the field's name
     * @param desc the field's descriptor
     * @param value the new value
     * @return true if the value was set
     */
    public boolean setObjectFieldValue(ObjectInstance obj, String owner, String name, String desc, Object value)
    {
        if (!isPaused())
        {
            notifyError("Cannot edit field: debugger not paused");
            return false;
        }
        if (isAnimating())
        {
            notifyError("Cannot edit field: animation in progress");
            return false;
        }
        if (obj == null)
        {
            notifyError("Cannot edit field: object is null");
            return false;
        }
        try
        {
            obj.setField(owner, name, desc, value);
            updateState();
            return true;
        }
        catch (Exception e)
        {
            notifyError("Failed to set field value: " + e.getMessage());
            return false;
        }
    }

    /**
     * Adds a listener; null is ignored.
     *
     * @param listener the listener
     */
    public void addListener(DebugListener listener)
    {
        if (listener != null)
        {
            listeners.add(listener);
        }
    }

    /**
     * Removes a listener; null is ignored.
     *
     * @param listener the listener
     */
    public void removeListener(DebugListener listener)
    {
        if (listener != null)
        {
            listeners.remove(listener);
        }
    }

    private boolean canStep()
    {
        if (!started)
        {
            notifyError("Cannot step: Session not started");
            return false;
        }
        if (!yabrSession.isPaused())
        {
            notifyError("Cannot step: Session not paused");
            return false;
        }
        return true;
    }

    private void updateState()
    {
        List<FrameView> callStack = yabrSession.getCallStack();
        if (!callStack.isEmpty())
        {
            lastState = describeState(callStack);
            notifyStateChanged(lastState);
        }
    }

    private DebugStateModel describeState(List<FrameView> callStack)
    {
        List<FrameEntry> frames = new ArrayList<>();
        for (FrameView frame : callStack)
        {
            MethodEntry method = frame.getMethod();
            frames.add(new FrameEntry(method.getOwnerName(), method.getName(), method.getDesc(), frame.getOffset(), frame.getLineNumber(), frames.isEmpty()));
        }

        List<StackEntry> stack = new ArrayList<>();
        List<LocalEntry> locals = new ArrayList<>();
        try
        {
            FrameView top = callStack.get(0);
            List<String> types = top.getOperandTypes();
            for (int i = 0; i < types.size(); i++)
            {
                Object value = top.getOperand(i);
                ValueKind kind = ValueKind.of(types.get(i), value);
                stack.add(new EditableStackEntry(i, machine.describe(value), kind.name(), "", kind.isWide(), kind, value));
            }
            for (Map.Entry<Integer, String> local : top.getLocalTypes().entrySet())
            {
                Object value = top.getLocal(local.getKey(), local.getValue());
                ValueKind kind = ValueKind.of(local.getValue(), value);
                locals.add(new EditableLocalEntry(local.getKey(), "local" + local.getKey(), kind.name(), machine.describe(value), false, kind, value));
            }
        }
        catch (FrameException | MissingClassException e)
        {
            notifyError("Cannot tell the types of the locals and the stack: " + e.getMessage());
        }

        FrameEntry current = frames.get(0);
        return DebugStateModel.builder()
                .className(current.getClassName())
                .methodName(current.getMethodName())
                .descriptor(current.getDescriptor())
                .instructionIndex(current.getInstructionIndex())
                .lineNumber(current.getLineNumber())
                .operandStack(stack)
                .localVariables(locals)
                .callStack(frames)
                .build();
    }

    private void notifyStateChanged(DebugStateModel state)
    {
        for (DebugListener listener : listeners)
        {
            try
            {
                listener.onStateChanged(state);
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("Listener exception in onStateChanged: " + e.getMessage());
            }
        }
    }

    private void notifySessionStarted()
    {
        for (DebugListener listener : listeners)
        {
            try
            {
                listener.onSessionStarted();
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("Listener exception in onSessionStarted: " + e.getMessage());
            }
        }
    }

    private void notifySessionStopped(String reason)
    {
        for (DebugListener listener : listeners)
        {
            try
            {
                listener.onSessionStopped(reason);
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("Listener exception in onSessionStopped: " + e.getMessage());
            }
        }
    }

    private void notifyBreakpointHit(String location)
    {
        for (DebugListener listener : listeners)
        {
            try
            {
                listener.onBreakpointHit(location);
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("Listener exception in onBreakpointHit: " + e.getMessage());
            }
        }
    }

    private void notifyError(String message)
    {
        for (DebugListener listener : listeners)
        {
            try
            {
                listener.onError(message);
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("Listener exception in onError: " + e.getMessage());
            }
        }
    }
}
