package com.tonic.service.vm;

import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.service.debug.DebugStop;
import com.tonic.service.debug.DebugTarget;
import com.tonic.service.debug.DebugThread;
import com.tonic.service.debug.DebugValues;
import com.tonic.service.debug.LocalSlot;
import com.tonic.service.debug.ProjectCode;
import com.tonic.service.debug.Variable;
import com.tonic.service.live.LiveNames;
import com.tonic.yabr.analysis.execution.debug.DebugSession;
import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Outcome;
import com.tonic.yabr.analysis.frame.FrameException;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.CodeAttribute;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** A method that runs under the debugger in JStudio's own VM. */
public final class VmTarget implements DebugTarget
{
    private static final int ACC_STATIC = 0x0008;
    private static final int MOST_CHARACTERS = 200;

    private final String title;
    private final ProjectCode project;
    private final VmInstance machine;
    private final DebugSession session;
    private final boolean returnsValue;
    private final long instructionsBefore;
    private volatile Set<CodePlace> breakpoints = Set.of();
    private volatile boolean pausing;
    private volatile boolean closed;
    private List<FrameView> stack = List.of();

    /**
     * Prepares a call. It starts with the first move.
     *
     * @param title a short name for the window
     * @param names the names the method is started with
     * @param machine the VM that runs it
     * @param method the method, as the VM knows it
     * @param arguments the values for its parameters, the receiver first for an instance method
     * @param mostInstructions after how many instructions a move counts as paused
     * @throws IllegalArgumentException if the method has no code or cannot be called with the arguments
     */
    public VmTarget(String title, LiveNames names, VmInstance machine, MethodEntry method, Object[] arguments, long mostInstructions)
    {
        if (method.getCodeAttribute() == null)
        {
            throw new IllegalArgumentException(method.getName() + " is abstract or native and has no code to step through");
        }
        this.title = title;
        this.returnsValue = !method.getDesc().endsWith(")V");
        this.project = new ProjectCode(names);
        this.machine = machine;
        this.session = machine.startDebugSession(method, mostInstructions, arguments);
        this.instructionsBefore = machine.getVm().getInstructionCount();
    }

    /**
     * Counts the work done so far.
     *
     * @return the number of instructions the method has run
     */
    public long getInstructionsRun()
    {
        return machine.getVm().getInstructionCount() - instructionsBefore;
    }

    /**
     * Tells whether the method is over.
     *
     * @return true once it has returned, thrown or was ended by the VM
     */
    public boolean hasEnded()
    {
        return session.getOutcome() != null && session.getOutcome().getStatus() != Outcome.Status.PAUSED;
    }

    /**
     * Writes down what the method returned.
     *
     * @return the value as text, or null when it is void or did not return
     */
    public String getReturnValue()
    {
        Outcome outcome = session.getOutcome();
        return returnsValue && outcome != null && outcome.getStatus() == Outcome.Status.RETURNED ? machine.describe(outcome.getValue()) : null;
    }

    /**
     * Says why the method did not return.
     *
     * @return the exception with its trace or the reason the VM ended it, or null when it returned
     */
    public String getFailure()
    {
        return machine.failureOf(session.getOutcome());
    }

    /**
     * Tells which line of the code it was compiled from an activation is at.
     *
     * @param frame the position of the activation in the call stack
     * @return the line, or -1 when the class does not record lines
     */
    public int getLineNumber(int frame)
    {
        return stack.get(frame).getLineNumber();
    }

    @Override
    public String getTitle()
    {
        return title;
    }

    @Override
    public boolean endsWhenClosed()
    {
        return true;
    }

    @Override
    public DebugStop go(Move move)
    {
        pausing = false;
        int depth = stack.size();
        Outcome outcome = run(move);
        List<FrameView> reached = session.getCallStack();
        while (move == Move.INTO && outcome.getStatus() == Outcome.Status.PAUSED && !pausing && !closed && reached.size() > depth && depth > 0 && !project.isOwn(reached.get(0).getMethod().getOwnerName()))
        {
            outcome = session.stepInto();
            reached = session.getCallStack();
        }
        if (closed)
        {
            stack = List.of();
            return DebugStop.ended("Stopped");
        }
        boolean cutShort = outcome.getStatus() == Outcome.Status.INTERRUPTED || outcome.getStatus() == Outcome.Status.INSTRUCTION_LIMIT;
        if (cutShort)
        {
            outcome = session.stepInto();
        }
        return arrive(outcome, cutShort || pausing, move);
    }

    private Outcome run(Move move)
    {
        switch (move)
        {
            case INSTRUCTION:
            case INTO:
                return session.stepInto();
            case OVER:
                return session.stepOver();
            case OUT:
                return session.stepOut();
            default:
                return session.resume();
        }
    }

    private DebugStop arrive(Outcome outcome, boolean paused, Move move)
    {
        if (outcome.getStatus() != Outcome.Status.PAUSED)
        {
            stack = List.of();
            return DebugStop.ended(describeEnding());
        }
        stack = session.getCallStack();
        CodePlace place = placeOf(stack.get(0));
        DebugStop.Reason reason = paused ? DebugStop.Reason.PAUSE : DebugStop.Reason.STEP;
        return new DebugStop(breakpoints.contains(place) || move == Move.RUN && !paused ? DebugStop.Reason.BREAKPOINT : reason, place, stack.size());
    }

    private String describeEnding()
    {
        String failure = getFailure();
        if (failure != null)
        {
            return "Ended: " + failure;
        }
        return returnsValue ? "Returned " + getReturnValue() : "Returned";
    }

    private static CodePlace placeOf(FrameView frame)
    {
        MethodEntry method = frame.getMethod();
        return new CodePlace(new MemberName(method.getOwnerName(), method.getName(), method.getDesc()), frame.getOffset());
    }

    @Override
    public void pause()
    {
        pausing = true;
        machine.interrupt();
    }

    @Override
    public void close()
    {
        closed = true;
        machine.interrupt();
    }

    @Override
    public void setBreakpoints(Collection<CodePlace> places)
    {
        Set<CodePlace> before = breakpoints;
        breakpoints = Set.copyOf(places);
        before.stream().filter(place -> !breakpoints.contains(place)).forEach(place -> forMethod(place, method -> session.removeBreakpoint(method, place.getOffset())));
        breakpoints.stream().filter(place -> !before.contains(place)).forEach(place -> forMethod(place, method -> session.addBreakpoint(method, place.getOffset())));
    }

    private void forMethod(CodePlace place, Consumer<MethodEntry> action)
    {
        MethodEntry method = machine.findMethod(place.getMethod().getOwner(), place.getMethod().getName(), place.getMethod().getDescriptor());
        if (method != null)
        {
            action.accept(method);
        }
    }

    @Override
    public List<DebugThread> getThreads()
    {
        return List.of(new DebugThread(0, "main"));
    }

    @Override
    public void select(long id)
    {
        stack = session.getCallStack();
    }

    @Override
    public List<CodePlace> getCallStack()
    {
        return stack.stream().map(VmTarget::placeOf).collect(Collectors.toList());
    }

    @Override
    public MethodEntry getMethod(int frame)
    {
        return stack.get(frame).getMethod();
    }

    @Override
    public byte[] getCode(int frame)
    {
        CodeAttribute code = stack.get(frame).getMethod().getCodeAttribute();
        return code == null ? new byte[0] : code.getCode();
    }

    @Override
    public List<Variable> getVariables(int frame)
    {
        FrameView activation = stack.get(frame);
        MethodEntry method = activation.getMethod();
        List<Variable> variables = new ArrayList<>();
        if ((method.getAccess() & ACC_STATIC) == 0)
        {
            String type = "L" + method.getOwnerName() + ";";
            variables.add(variable("this", type, activation.getLocal(0, type), new LocalSlot(0, "this", type, -1), null));
        }
        project.slotsAt(placeOf(activation), method.getCodeAttribute().getCode(), method).forEach(slot ->
        {
            Object value = activation.getLocal(slot.getSlot(), slot.getDescriptor());
            variables.add(variable(slot.getName(), slot.getDescriptor(), value, slot, given -> activation.setLocal(slot.getSlot(), slot.getDescriptor(), given)));
        });
        return variables;
    }

    @Override
    public boolean hasOperandStack()
    {
        return true;
    }

    @Override
    public List<Variable> getOperandStack(int frame)
    {
        FrameView activation = stack.get(frame);
        List<String> types;
        try
        {
            types = activation.getOperandTypes();
        }
        catch (FrameException e)
        {
            return List.of();
        }
        List<Variable> operands = new ArrayList<>();
        for (int i = types.size() - 1; i >= 0; i--)
        {
            int index = i;
            operands.add(variable("stack " + i, types.get(i), activation.getOperand(i), null, given -> activation.setOperand(index, given)));
        }
        return operands;
    }

    private Variable variable(String name, String declared, Object value, LocalSlot slot, Consumer<Object> writer)
    {
        Consumer<Object> converting = writer == null ? null : given -> writer.accept(machine.getConverter().toVm(given, declared));
        if (!(value instanceof ObjectInstance))
        {
            return new Variable(name, declared, project.typeName(declared), DebugValues.plain(value), slot, null, converting);
        }
        ObjectInstance object = (ObjectInstance) value;
        if (object.getClassName().equals("java/lang/String"))
        {
            return new Variable(name, declared, "String", DebugValues.plain(machine.getVm().stringValue(object)), slot, null, converting);
        }
        String type = object instanceof ArrayInstance ? "[" + ((ArrayInstance) object).getComponentType() : "L" + object.getClassName() + ";";
        return new Variable(name, declared, project.typeName(type), textOf(object, project.typeInProject(type)), slot, partsOf(object), converting);
    }

    private static String textOf(ObjectInstance object, String type)
    {
        if (!(object instanceof ArrayInstance))
        {
            return DebugValues.object(type, object.getIdentityHashCode());
        }
        ArrayInstance array = (ArrayInstance) object;
        return type.equals("[C") ? DebugValues.characters(array.getLength(), charactersOf(array)) : DebugValues.array(type, array.getLength());
    }

    private static String charactersOf(ArrayInstance array)
    {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < Math.min(array.getLength(), MOST_CHARACTERS); i++)
        {
            text.append(array.get(i));
        }
        return text.toString();
    }

    private Supplier<List<Variable>> partsOf(ObjectInstance object)
    {
        if (!(object instanceof ArrayInstance))
        {
            return () -> fieldsOf(object);
        }
        ArrayInstance array = (ArrayInstance) object;
        return () -> DebugValues.elements(array.getLength(), (start, count) ->
        {
            List<Variable> elements = new ArrayList<>();
            for (int i = start; i < start + count; i++)
            {
                int index = i;
                elements.add(variable(DebugValues.elementName(i), array.getComponentType(), array.get(i), null, given -> array.set(index, given)));
            }
            return elements;
        });
    }

    private List<Variable> fieldsOf(ObjectInstance object)
    {
        List<Variable> fields = new ArrayList<>();
        ClassFile owner = machine.getClassPool().get(object.getClassName());
        while (owner != null)
        {
            for (FieldEntry field : owner.getFields())
            {
                if ((field.getAccess() & ACC_STATIC) == 0)
                {
                    fields.add(field(object, new MemberName(owner.getClassName(), field.getName(), field.getDesc())));
                }
            }
            owner = owner.getSuperClassName() == null ? null : machine.getClassPool().get(owner.getSuperClassName());
        }
        return fields;
    }

    private Variable field(ObjectInstance object, MemberName field)
    {
        Object value = object.getField(field.getOwner(), field.getName(), field.getDescriptor());
        return variable(project.inProject(field).getName(), field.getDescriptor(), value, null, given -> object.setField(field.getOwner(), field.getName(), field.getDescriptor(), given));
    }

    @Override
    public String getOutput()
    {
        String printed = new String(machine.getVm().getStandardOutput(), StandardCharsets.UTF_8);
        String errors = new String(machine.getVm().getStandardError(), StandardCharsets.UTF_8);
        return errors.isEmpty() ? printed : printed + errors;
    }
}
