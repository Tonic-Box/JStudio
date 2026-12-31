package com.tonic.plugin.context;

import com.tonic.model.CodePlace;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.VmDebugApi;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.debug.Variable;
import com.tonic.service.live.LiveNames;
import com.tonic.service.vm.ProgramClasses;
import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.VmLimits;
import com.tonic.service.vm.VmTarget;
import com.tonic.yabr.parser.MethodEntry;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Keeps up to 16 debugged methods by random handles, each in a VM of its own; thread-safe. */
public class VmDebugApiImpl implements VmDebugApi
{

    private static final int MAX_SESSIONS = 16;

    private final Map<String, Session> sessions = new LinkedHashMap<>();

    @Override
    public DebugState start(String className, String methodName, String descriptor, List<ArgSpec> args, boolean recursive)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            throw new IllegalStateException("No project loaded. Load a project before starting a VM session.");
        }
        LiveNames names = new LiveNames(project);
        VmLimits limits = VmLimits.saved();
        VmInstance machine = new VmInstance(new ProgramClasses(names), limits, recursive);
        MethodEntry method = machine.requireMethod(className, methodName, descriptor);
        VmTarget target = new VmTarget(methodName, names, machine, method, VmValueBuilder.build(machine, args), limits.getInstructions());
        Session session = new Session(UUID.randomUUID().toString(), target);
        synchronized (sessions)
        {
            stopOldest();
            sessions.put(session.handle, session);
        }
        return session.move(Move.INSTRUCTION);
    }

    private void stopOldest()
    {
        Iterator<Session> oldest = sessions.values().iterator();
        while (sessions.size() >= MAX_SESSIONS)
        {
            oldest.next().target.close();
            oldest.remove();
        }
    }

    private Session find(String handle)
    {
        synchronized (sessions)
        {
            return sessions.get(handle);
        }
    }

    @Override
    public DebugState step(String handle, StepMode mode)
    {
        Session session = find(handle);
        return session == null ? inactive(handle, null) : session.move(moveOf(mode));
    }

    private static Move moveOf(StepMode mode)
    {
        switch (mode)
        {
            case OVER:
                return Move.OVER;
            case OUT:
                return Move.OUT;
            default:
                return Move.INSTRUCTION;
        }
    }

    @Override
    public DebugState current(String handle)
    {
        Session session = find(handle);
        return session == null ? inactive(handle, null) : session.look();
    }

    @Override
    public boolean isActive(String handle)
    {
        return current(handle).isActive();
    }

    @Override
    public void stop(String handle)
    {
        Session session;
        synchronized (sessions)
        {
            session = sessions.remove(handle);
        }
        if (session != null)
        {
            session.target.close();
        }
    }

    private static DebugState inactive(String handle, DebugResult result)
    {
        return new DebugState(handle, false, result != null, result, "", "", "", -1, -1, List.of(), List.of(), List.of());
    }

    private static DebugState stateOf(String handle, VmTarget target)
    {
        DebugResult result = resultOf(target);
        List<CodePlace> callStack = target.getCallStack();
        if (result != null || callStack.isEmpty())
        {
            return inactive(handle, result);
        }
        List<Frame> frames = new ArrayList<>();
        for (CodePlace place : callStack)
        {
            int index = frames.size();
            frames.add(new Frame(place.getMethod().getOwner(), place.getMethod().getName(), place.getMethod().getDescriptor(), place.getOffset(), target.getLineNumber(index), index == 0));
        }
        List<StackSlot> operands = new ArrayList<>();
        List<Variable> fromTop = target.getOperandStack(0);
        for (int i = 0; i < fromTop.size(); i++)
        {
            Variable operand = fromTop.get(fromTop.size() - 1 - i);
            operands.add(new StackSlot(i, operand.getValue(), operand.getType(), operand.getType().equals("long") || operand.getType().equals("double")));
        }
        List<Local> locals = target.getVariables(0).stream().map(local -> new Local(local.getSlot(), local.getName(), local.getType(), local.getValue())).collect(Collectors.toList());
        Frame top = frames.get(0);
        return new DebugState(handle, true, false, null, top.getClassName(), top.getMethodName(), top.getDescriptor(), top.getPc(), top.getLine(), operands, locals, frames);
    }

    private static DebugResult resultOf(VmTarget target)
    {
        return target.hasEnded() ? new DebugResult(target.getFailure() == null, target.getReturnValue(), target.getFailure(), target.getInstructionsRun()) : null;
    }

    /** A debugged method, moved and looked at by one thread at a time. Closing its target needs no turn, so that it also ends a move that is under way. */
    @RequiredArgsConstructor
    private static final class Session
    {

        private final String handle;
        private final VmTarget target;

        private synchronized DebugState move(Move move)
        {
            if (!target.hasEnded())
            {
                target.go(move);
            }
            return stateOf(handle, target);
        }

        private synchronized DebugState look()
        {
            return stateOf(handle, target);
        }
    }
}
