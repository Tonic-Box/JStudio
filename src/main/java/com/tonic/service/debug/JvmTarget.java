package com.tonic.service.debug;

import com.sun.jdi.InconsistentDebugInfoException;
import com.sun.jdi.InternalException;
import com.sun.jdi.NativeMethodException;
import com.sun.jdi.VMDisconnectedException;
import com.sun.jdi.VirtualMachine;
import com.tonic.live.debug.JvmDebugger;
import com.tonic.live.debug.JvmField;
import com.tonic.live.debug.JvmFrame;
import com.tonic.live.debug.JvmPlace;
import com.tonic.live.debug.JvmStop;
import com.tonic.live.debug.JvmValue;
import com.tonic.live.debug.ObjectParking;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.live.value.TypeNames;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.trace.TracedCode;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** A program in a JVM of its own, debugged over a socket. Such a JVM does not show its operand stack. */
public final class JvmTarget implements DebugTarget
{
    private static final String AGENT_THREADS = "jstudio-live-java-agent";
    private static final int MOST_CHARACTERS = 200;

    private final String title;
    private final ProjectCode project;
    private final JvmDebugger debugger;
    /** The breakpoints in code that the program does not run. */
    private final Set<JvmPlace> unreachable = ConcurrentHashMap.newKeySet();
    private List<JvmFrame> stack = List.of();

    /**
     * Takes over a JVM. It starts, if it waited for the debugger, with the first move.
     *
     * @param jvm the connection to it
     * @param title a short name for the window
     * @param names the names its classes were started with
     * @param suspendAll whether a breakpoint stops every thread or only the one that reached it
     */
    public JvmTarget(VirtualMachine jvm, String title, LiveNames names, boolean suspendAll)
    {
        this.title = title;
        this.project = new ProjectCode(names);
        this.debugger = new JvmDebugger(jvm, AGENT_THREADS, className -> project.isOwn(internal(className)), this::findOffset, suspendAll);
    }

    private int findOffset(JvmPlace place, byte[] running)
    {
        int offset = project.offsetIn(placeOf(place), running);
        if (offset >= 0)
        {
            unreachable.remove(place);
        }
        else if (unreachable.add(place))
        {
            ConsoleLogService.getInstance().warn("The breakpoint in " + project.inProject(placeOf(place).getMethod()) + " does not stop " + title + ", which runs other code there than the project has.");
        }
        return offset;
    }

    private static String internal(String binaryName)
    {
        return binaryName.replace('.', '/');
    }

    /**
     * Gives the live tools access to the objects a debugger can find.
     *
     * @return hands objects over to the agent
     */
    public ObjectParking getObjectParking()
    {
        return debugger.getObjectParking();
    }

    @Override
    public void setSuspendAll(boolean all)
    {
        whileConnected(() -> debugger.setSuspendAll(all));
    }

    private void whileConnected(Runnable action)
    {
        try
        {
            action.run();
        }
        catch (VMDisconnectedException e)
        {
            debugger.close();
        }
    }

    @Override
    public void codeReplaced()
    {
        whileConnected(debugger::codeReplaced);
    }

    @Override
    public String getTitle()
    {
        return title;
    }

    @Override
    public boolean endsWhenClosed()
    {
        return false;
    }

    @Override
    public DebugStop go(Move move) throws InterruptedException
    {
        int depth = stack.size();
        JvmStop stop = debugger.go(stepOf(move));
        while (move == Move.INTO && stop.getReason() == JvmStop.Reason.STEP && stop.getDepth() > depth && !project.isOwn(internal(stop.getPlace().getClassName())))
        {
            stop = debugger.go(JvmDebugger.Step.OUT);
        }
        while (stop.getReason() == JvmStop.Reason.STEP && isBetweenOwnCode(debugger.getFrames()))
        {
            stop = debugger.go(JvmDebugger.Step.OVER);
        }
        return arrive(stop);
    }

    /** Tells whether a thread is at an instruction that was only added to trace the method. */
    private static boolean isBetweenOwnCode(List<JvmFrame> frames)
    {
        TracedCode traced = frames.isEmpty() ? null : tracedCode(frames.get(0));
        return traced != null && !traced.isOwn(frames.get(0).getPlace().getOffset());
    }

    private static TracedCode tracedCode(JvmFrame frame)
    {
        return ProjectCode.tracedCode(placeOf(frame.getPlace()).getMethod(), frame.getCode());
    }

    private void readStack()
    {
        stack = debugger.getFrames().stream().map(JvmTarget::untraced).collect(Collectors.toList());
    }

    /** Shows an activation of a traced method as if it was not traced. */
    private static JvmFrame untraced(JvmFrame frame)
    {
        TracedCode traced = tracedCode(frame);
        if (traced == null)
        {
            return frame;
        }
        JvmPlace place = frame.getPlace();
        return new JvmFrame(new JvmPlace(place.getClassName(), place.getMethodName(), place.getDescriptor(), traced.toOwn(place.getOffset())), frame.isOfStaticMethod(), traced.getOwnCode());
    }

    private static JvmDebugger.Step stepOf(Move move)
    {
        switch (move)
        {
            case INSTRUCTION:
                return JvmDebugger.Step.INSTRUCTION;
            case INTO:
                return JvmDebugger.Step.INTO;
            case OVER:
                return JvmDebugger.Step.OVER;
            case OUT:
                return JvmDebugger.Step.OUT;
            default:
                return null;
        }
    }

    private DebugStop arrive(JvmStop stop)
    {
        if (stop.getReason() == JvmStop.Reason.ENDED)
        {
            stack = List.of();
            return DebugStop.ended("The connection to the program has ended");
        }
        readStack();
        return new DebugStop(reasonOf(stop.getReason()), stack.isEmpty() ? null : placeOf(stack.get(0).getPlace()), stop.getDepth());
    }

    private static DebugStop.Reason reasonOf(JvmStop.Reason reason)
    {
        switch (reason)
        {
            case BREAKPOINT:
                return DebugStop.Reason.BREAKPOINT;
            case STEP:
                return DebugStop.Reason.STEP;
            default:
                return DebugStop.Reason.PAUSE;
        }
    }

    private static CodePlace placeOf(JvmPlace place)
    {
        return new CodePlace(new MemberName(internal(place.getClassName()), place.getMethodName(), place.getDescriptor()), place.getOffset());
    }

    @Override
    public void whenEnded(Runnable action)
    {
        debugger.whenEnded(action);
    }

    @Override
    public void pause()
    {
        whileConnected(debugger::pause);
    }

    @Override
    public void close()
    {
        debugger.close();
    }

    @Override
    public void setBreakpoints(Collection<CodePlace> places)
    {
        whileConnected(() -> debugger.setBreakpoints(places.stream().map(place -> new JvmPlace(place.getMethod().getOwner().replace('/', '.'), place.getMethod().getName(), place.getMethod().getDescriptor(), place.getOffset())).collect(Collectors.toList())));
    }

    @Override
    public List<DebugThread> getThreads()
    {
        return debugger.getThreads().stream().map(thread -> new DebugThread(thread.getId(), thread.getName())).collect(Collectors.toList());
    }

    @Override
    public void select(long id)
    {
        debugger.select(id);
        readStack();
    }

    @Override
    public List<CodePlace> getCallStack()
    {
        return stack.stream().map(frame -> placeOf(frame.getPlace())).collect(Collectors.toList());
    }

    @Override
    public MethodEntry getMethod(int frame)
    {
        JvmFrame activation = stack.get(frame);
        return project.methodOf(placeOf(activation.getPlace()), activation.getCode());
    }

    @Override
    public byte[] getCode(int frame)
    {
        return stack.get(frame).getCode();
    }

    @Override
    public List<Variable> getVariables(int frame)
    {
        JvmFrame activation = stack.get(frame);
        CodePlace place = placeOf(activation.getPlace());
        List<Variable> variables = new ArrayList<>();
        if (!activation.isOfStaticMethod())
        {
            String type = "L" + place.getMethod().getOwner() + ";";
            variables.add(variable("this", type, debugger.getReceiver(frame), new LocalSlot(0, "this", type, -1), null));
        }
        if (activation.getCode().length == 0)
        {
            return variables;
        }
        List<LocalSlot> slots = project.slotsAt(place, activation.getCode(), null);
        variables.addAll(slots == null ? arguments(frame, place.getMethod().getDescriptor()) : slots.stream().map(slot -> local(frame, slot)).collect(Collectors.toList()));
        return variables;
    }

    private Variable local(int frame, LocalSlot slot)
    {
        String readAs = slot.getDescriptor().length() == 1 ? slot.getDescriptor() : "Ljava/lang/Object;";
        try
        {
            return variable(slot.getName(), slot.getDescriptor(), debugger.getSlot(frame, slot.getSlot(), readAs), slot, value -> debugger.setSlot(frame, slot.getSlot(), readAs, value));
        }
        catch (InconsistentDebugInfoException | InternalException e)
        {
            return new Variable(slot.getName(), null, project.typeName(slot.getDescriptor()), "not readable here", slot, null, null);
        }
    }

    private List<Variable> arguments(int frame, String descriptor)
    {
        List<String> types = TypeDescriptor.argumentDescriptors(descriptor);
        List<JvmValue> values;
        try
        {
            values = debugger.getArguments(frame);
        }
        catch (NativeMethodException | InternalException e)
        {
            return List.of();
        }
        List<Variable> arguments = new ArrayList<>();
        for (int i = 0; i < Math.min(types.size(), values.size()); i++)
        {
            arguments.add(variable("argument " + (i + 1), types.get(i), values.get(i), null, null));
        }
        return arguments;
    }

    private Variable variable(String name, String declared, JvmValue value, LocalSlot slot, Consumer<Object> writer)
    {
        Consumer<Object> checked = writer == null ? null : given ->
        {
            if (declared.length() > 1 && given != null && !(given instanceof String))
            {
                throw new IllegalArgumentException("An object of another JVM can only be replaced by a text or null");
            }
            writer.accept(given);
        };
        if (!value.isObject())
        {
            Object plain = value.getPlain();
            return new Variable(name, declared, project.typeName(plain instanceof String ? "Ljava/lang/String;" : declared), DebugValues.plain(plain), slot, null, checked);
        }
        String type = project.typeInProject(value.getDescriptor());
        return new Variable(name, declared, TypeNames.simple(type), textOf(value, type), slot, partsOf(value), checked);
    }

    private static String textOf(JvmValue value, String type)
    {
        if (value.getLength() < 0)
        {
            return DebugValues.object(type, value.getId());
        }
        return type.equals("[C") ? DebugValues.characters(value.getLength(), value.getCharacters(MOST_CHARACTERS)) : DebugValues.array(type, value.getLength());
    }

    private Supplier<List<Variable>> partsOf(JvmValue value)
    {
        if (value.getLength() >= 0)
        {
            String element = value.getDescriptor().substring(1);
            return () -> DebugValues.elements(value.getLength(), (start, count) -> elements(value, element, start, count));
        }
        return () -> debugger.getFields(value).stream().map(field -> field(value, field)).collect(Collectors.toList());
    }

    private List<Variable> elements(JvmValue array, String element, int start, int count)
    {
        List<Variable> elements = new ArrayList<>();
        for (JvmValue value : debugger.getElements(array, start, count))
        {
            int index = start + elements.size();
            elements.add(variable(DebugValues.elementName(index), element, value, null, given -> debugger.setElement(array, index, given)));
        }
        return elements;
    }

    private Variable field(JvmValue object, JvmField field)
    {
        MemberName name = project.inProject(new MemberName(internal(field.getOwner()), field.getName(), field.getDescriptor()));
        return variable(name.getName(), field.getDescriptor(), field.getValue(), null, given -> debugger.setField(object, field, given));
    }

    @Override
    public boolean hasOperandStack()
    {
        return false;
    }

    @Override
    public List<Variable> getOperandStack(int frame)
    {
        return List.of();
    }

    @Override
    public String getOutput()
    {
        return null;
    }
}
