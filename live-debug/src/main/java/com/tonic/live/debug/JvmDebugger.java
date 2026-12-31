package com.tonic.live.debug;

import com.sun.jdi.ArrayReference;
import com.sun.jdi.ClassNotLoadedException;
import com.sun.jdi.Field;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.InternalException;
import com.sun.jdi.InvalidTypeException;
import com.sun.jdi.Location;
import com.sun.jdi.Method;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.StackFrame;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.VMDisconnectedException;
import com.sun.jdi.Value;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.ClassPrepareEvent;
import com.sun.jdi.event.Event;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.event.LocatableEvent;
import com.sun.jdi.event.StepEvent;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.ClassPrepareRequest;
import com.sun.jdi.request.EventRequest;
import com.sun.jdi.request.StepRequest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.function.Predicate;
import java.util.function.ToIntBiFunction;
import java.util.stream.Collectors;

/** A JVM under a debugger. One thread moves the program and looks into it while it stands still; setting breakpoints, pausing and closing may come from any thread. */
public final class JvmDebugger implements AutoCloseable
{
    /** How far one step goes. */
    public enum Step
    {
        /** One instruction, into whatever it calls. */
        INSTRUCTION,
        /** One instruction, into what it calls except for the classes of the JDK. */
        INTO,
        /** One instruction; what it calls runs to its end. */
        OVER,
        /** Until the method has returned. */
        OUT
    }

    /** What a JVM answers when it has forgotten a breakpoint itself. */
    private static final int NOT_FOUND = 41;
    private static final List<String> JDK_CLASSES = List.of("java.*", "javax.*", "jdk.*", "sun.*", "com.sun.*");

    private final VirtualMachine vm;
    private final String sparedThreads;
    private final Predicate<String> ownClasses;
    private final ToIntBiFunction<JvmPlace, byte[]> offsets;
    private final BlockingQueue<JvmStop> stops = new LinkedBlockingQueue<>();
    private final Map<JvmPlace, List<BreakpointRequest>> breakpoints = new LinkedHashMap<>();
    private final Map<String, ClassPrepareRequest> awaitedClasses = new HashMap<>();
    private volatile Runnable endAction = () -> {
    };
    private boolean suspendAll;
    private boolean started;
    private JvmStop current;
    private ThreadReference thread;
    /** The stack of the chosen thread as it was read last, or empty while it runs. */
    private List<JvmFrame> listed = List.of();
    /** What ran when code was replaced, by the distance from the bottom of the stack. The JVM no longer says which method such an activation is of. */
    private Map<Integer, JvmFrame> replaced = Map.of();
    private ThreadReference threadOfReplaced;

    /**
     * Takes over a JVM.
     *
     * @param vm the JVM
     * @param sparedThreads the start of the names of threads that go on running while the program is stopped
     * @param ownClasses recognizes the classes to show first when the program is paused, by binary name
     * @param offsets finds the instruction of a breakpoint in the bytecode the JVM runs; a negative number leaves the breakpoint out
     * @param suspendAll whether a breakpoint stops every thread or only the one that reached it
     */
    public JvmDebugger(VirtualMachine vm, String sparedThreads, Predicate<String> ownClasses, ToIntBiFunction<JvmPlace, byte[]> offsets, boolean suspendAll)
    {
        this.vm = vm;
        this.sparedThreads = sparedThreads;
        this.ownClasses = ownClasses;
        this.offsets = offsets;
        this.suspendAll = suspendAll;
    }

    /**
     * Gives access to the heap for the live tools.
     *
     * @return parks objects where the agent finds them
     */
    public ObjectParking getObjectParking()
    {
        return new ObjectParking(vm);
    }

    private void takeEvents()
    {
        try
        {
            while (true)
            {
                handle(vm.eventQueue().remove());
            }
        }
        catch (VMDisconnectedException | InterruptedException e)
        {
            stops.add(JvmStop.ended());
            endAction.run();
        }
    }

    /**
     * Asks to be told when the JVM ends or the connection to it is lost, also while it is stopped.
     *
     * @param action what to do then
     */
    public void whenEnded(Runnable action)
    {
        endAction = action;
    }

    private void handle(EventSet events)
    {
        LocatableEvent stopping = null;
        for (Event event : events)
        {
            if (event instanceof ClassPrepareEvent)
            {
                installIn(((ClassPrepareEvent) event).referenceType());
            }
            else if (event instanceof BreakpointEvent || event instanceof StepEvent && stopping == null)
            {
                stopping = (LocatableEvent) event;
            }
        }
        if (stopping == null)
        {
            events.resume();
            return;
        }
        JvmStop.Reason reason = stopping instanceof BreakpointEvent ? JvmStop.Reason.BREAKPOINT : JvmStop.Reason.STEP;
        stops.add(new JvmStop(reason, placeOf(stopping.location()), depthOf(stopping.thread()), stopping.thread(), stopping.request(), events));
    }

    private static JvmPlace placeOf(Location location)
    {
        Method method = location.method();
        return new JvmPlace(location.declaringType().name(), method.name(), method.signature(), (int) location.codeIndex());
    }

    private static int depthOf(ThreadReference thread)
    {
        try
        {
            return thread.frameCount();
        }
        catch (IncompatibleThreadStateException e)
        {
            return 0;
        }
    }

    /**
     * Lets the program run until it stops again. A JVM that waited for its debugger starts with the first call.
     *
     * @param step how far to go, or null to run until a breakpoint or a pause
     * @return why it stopped
     * @throws InterruptedException if the waiting thread is interrupted
     */
    public JvmStop go(Step step) throws InterruptedException
    {
        StepRequest request = step == null || thread == null ? null : request(step);
        JvmStop from = current;
        current = null;
        list(List.of());
        try
        {
            takeBackPauses();
            release(from);
            start();
            JvmStop next = stops.take();
            while (next.getReason() == JvmStop.Reason.STEP && next.getRequest() != request)
            {
                release(next);
                next = stops.take();
            }
            arrive(next);
            return next;
        }
        catch (VMDisconnectedException e)
        {
            return JvmStop.ended();
        }
        finally
        {
            delete(request == null ? List.of() : List.of(request));
        }
    }

    private void start()
    {
        if (started)
        {
            return;
        }
        started = true;
        Thread pump = new Thread(this::takeEvents, "jstudio-debugger-events");
        pump.setDaemon(true);
        pump.start();
    }

    private StepRequest request(Step step)
    {
        StepRequest request = vm.eventRequestManager().createStepRequest(thread, StepRequest.STEP_MIN, depthOf(step));
        if (step == Step.INTO)
        {
            JDK_CLASSES.forEach(request::addClassExclusionFilter);
        }
        request.setSuspendPolicy(suspendPolicy());
        request.addCountFilter(1);
        request.enable();
        return request;
    }

    private static int depthOf(Step step)
    {
        switch (step)
        {
            case OVER:
                return StepRequest.STEP_OVER;
            case OUT:
                return StepRequest.STEP_OUT;
            default:
                return StepRequest.STEP_INTO;
        }
    }

    private void arrive(JvmStop stop)
    {
        current = stop;
        thread = stop.getThread();
        if (stop.getReason() == JvmStop.Reason.ENDED)
        {
            stops.add(stop);
            return;
        }
        takeBackPauses();
        if (stop.getEvents() == null || stop.getEvents().suspendPolicy() == EventRequest.SUSPEND_ALL)
        {
            vm.allThreads().stream().filter(this::isSpared).forEach(JvmDebugger::wake);
        }
    }

    private void takeBackPauses()
    {
        while (stops.peek() != null && stops.peek().getReason() == JvmStop.Reason.PAUSE)
        {
            release(stops.remove());
        }
    }

    private boolean isSpared(ThreadReference candidate)
    {
        return candidate.name().startsWith(sparedThreads);
    }

    private static void wake(ThreadReference spared)
    {
        while (spared.suspendCount() > 0)
        {
            spared.resume();
        }
    }

    private void release(JvmStop stop)
    {
        if (stop == null)
        {
            return;
        }
        if (stop.getReason() == JvmStop.Reason.PAUSE)
        {
            vm.resume();
        }
        else if (stop.getEvents() != null)
        {
            stop.getEvents().resume();
        }
    }

    /** Stops every thread of the running program. */
    public void pause()
    {
        vm.suspend();
        ThreadReference shown = threadToShow();
        JvmPlace place = shown == null ? null : placeOf(top(shown));
        stops.add(new JvmStop(JvmStop.Reason.PAUSE, place, shown == null ? 0 : depthOf(shown), shown, null, null));
    }

    private ThreadReference threadToShow()
    {
        List<ThreadReference> candidates = vm.allThreads().stream().filter(candidate -> !isSpared(candidate) && depthOf(candidate) > 0).collect(Collectors.toList());
        return candidates.stream().filter(candidate -> ownClasses.test(top(candidate).declaringType().name())).findFirst().orElseGet(() -> candidates.stream().filter(this::runsOwnClass).findFirst().orElseGet(() -> candidates.stream().findFirst().orElse(null)));
    }

    private boolean runsOwnClass(ThreadReference candidate)
    {
        try
        {
            return candidate.frames().stream().anyMatch(frame -> ownClasses.test(frame.location().declaringType().name()));
        }
        catch (IncompatibleThreadStateException e)
        {
            return false;
        }
    }

    private static Location top(ThreadReference suspended)
    {
        try
        {
            return suspended.frame(0).location();
        }
        catch (IncompatibleThreadStateException e)
        {
            throw new IllegalStateException("The thread " + suspended.name() + " is running", e);
        }
    }

    /** Closes the connection. The program goes on without its debugger. */
    @Override
    public void close()
    {
        try
        {
            vm.dispose();
        }
        catch (VMDisconnectedException e)
        {
            stops.add(JvmStop.ended());
        }
    }

    /**
     * Lists the threads that stand still, with the one that stopped first.
     *
     * @return the threads
     */
    public List<JvmThread> getThreads()
    {
        List<JvmThread> threads = new ArrayList<>();
        ThreadReference stopped = current == null ? null : current.getThread();
        if (stopped != null)
        {
            threads.add(new JvmThread(stopped.uniqueID(), stopped.name()));
        }
        for (ThreadReference other : vm.allThreads())
        {
            if (!other.equals(stopped) && !isSpared(other) && other.isSuspended() && depthOf(other) > 0)
            {
                threads.add(new JvmThread(other.uniqueID(), other.name()));
            }
        }
        return threads;
    }

    /**
     * Chooses the thread whose stack is shown and which steps from now on.
     *
     * @param id the id of a thread that stands still
     */
    public void select(long id)
    {
        thread = vm.allThreads().stream().filter(candidate -> candidate.uniqueID() == id).findFirst().orElseThrow(() -> new IllegalStateException("The thread has ended"));
    }

    /**
     * Reads the stack of the chosen thread.
     *
     * @return its activations, the innermost first
     */
    public List<JvmFrame> getFrames()
    {
        if (thread == null)
        {
            return List.of();
        }
        List<StackFrame> stack = framesOf(thread);
        List<JvmFrame> frames = new ArrayList<>();
        for (StackFrame frame : stack)
        {
            frames.add(describe(frame, stack.size() - frames.size()));
        }
        list(frames);
        return frames;
    }

    private synchronized void list(List<JvmFrame> frames)
    {
        listed = List.copyOf(frames);
    }

    private JvmFrame describe(StackFrame frame, int height)
    {
        Location location = frame.location();
        Method method = location.method();
        if (method.isObsolete())
        {
            JvmFrame before = beforeReplacement(location.declaringType().name(), height);
            return before != null ? before.at((int) location.codeIndex()) : new JvmFrame(placeOf(location), frame.thisObject() == null, new byte[0]);
        }
        return new JvmFrame(placeOf(location), method.isStatic(), method.isNative() ? new byte[0] : method.bytecodes());
    }

    private synchronized JvmFrame beforeReplacement(String className, int height)
    {
        JvmFrame before = thread.equals(threadOfReplaced) ? replaced.get(height) : null;
        return before != null && before.getPlace().getClassName().equals(className) ? before : null;
    }

    private static List<StackFrame> framesOf(ThreadReference suspended)
    {
        try
        {
            return suspended.frames();
        }
        catch (IncompatibleThreadStateException e)
        {
            throw new IllegalStateException("The thread " + suspended.name() + " is running", e);
        }
    }

    private StackFrame frame(int index)
    {
        try
        {
            return thread.frame(index);
        }
        catch (IncompatibleThreadStateException e)
        {
            throw new IllegalStateException("The thread " + thread.name() + " is running", e);
        }
    }

    /**
     * Reads a local variable by its slot.
     *
     * @param frame the index of the activation, 0 for the innermost
     * @param slot the slot
     * @param descriptor the type the variable has there
     * @return its value
     */
    public JvmValue getSlot(int frame, int slot, String descriptor)
    {
        StackFrame activation = frame(frame);
        return new JvmValue(activation.getValue(SlotVariables.of(activation.location(), slot, descriptor)));
    }

    /**
     * Writes a local variable by its slot.
     *
     * @param frame the index of the activation, 0 for the innermost
     * @param slot the slot
     * @param descriptor the type the variable has there
     * @param value a boxed value of that type, a string, or null
     */
    public void setSlot(int frame, int slot, String descriptor, Object value)
    {
        StackFrame activation = frame(frame);
        write(() -> activation.setValue(SlotVariables.of(activation.location(), slot, descriptor), mirror(value)));
    }

    /**
     * Reads the object a method was called on.
     *
     * @param frame the index of the activation, 0 for the innermost
     * @return the object, or a null reference in a static method
     */
    public JvmValue getReceiver(int frame)
    {
        return new JvmValue(frame(frame).thisObject());
    }

    /**
     * Reads the arguments a method was called with, which need nothing known about its code.
     *
     * @param frame the index of the activation, 0 for the innermost
     * @return the current values of the parameters
     */
    public List<JvmValue> getArguments(int frame)
    {
        return frame(frame).getArgumentValues().stream().map(JvmValue::new).collect(Collectors.toList());
    }

    /**
     * Reads the instance fields of an object.
     *
     * @param object the object
     * @return its fields, those of its own class first
     */
    public List<JvmField> getFields(JvmValue object)
    {
        ObjectReference reference = (ObjectReference) object.getValue();
        List<Field> fields = reference.referenceType().allFields().stream().filter(field -> !field.isStatic()).collect(Collectors.toList());
        Map<Field, Value> values = reference.getValues(fields);
        return fields.stream().map(field -> new JvmField(field, new JvmValue(values.get(field)))).collect(Collectors.toList());
    }

    /**
     * Writes a field.
     *
     * @param object the object that has the field
     * @param field the field
     * @param value a boxed value of its type, a string, or null
     */
    public void setField(JvmValue object, JvmField field, Object value)
    {
        write(() -> ((ObjectReference) object.getValue()).setValue(field.getField(), mirror(value)));
    }

    /**
     * Reads elements of an array.
     *
     * @param array the array
     * @param start the index of the first element
     * @param count how many to read
     * @return the elements
     */
    public List<JvmValue> getElements(JvmValue array, int start, int count)
    {
        return count == 0 ? List.of() : ((ArrayReference) array.getValue()).getValues(start, count).stream().map(JvmValue::new).collect(Collectors.toList());
    }

    /**
     * Writes an element of an array.
     *
     * @param array the array
     * @param index the index of the element
     * @param value a boxed value of the element type, a string, or null
     */
    public void setElement(JvmValue array, int index, Object value)
    {
        write(() -> ((ArrayReference) array.getValue()).setValue(index, mirror(value)));
    }

    private interface Write
    {
        void run() throws InvalidTypeException, ClassNotLoadedException;
    }

    private static void write(Write write)
    {
        try
        {
            write.run();
        }
        catch (InvalidTypeException | ClassNotLoadedException e)
        {
            throw new IllegalArgumentException("The value does not fit: " + e.getMessage(), e);
        }
    }

    private Value mirror(Object value)
    {
        if (value == null)
        {
            return null;
        }
        if (value instanceof String)
        {
            return vm.mirrorOf((String) value);
        }
        if (value instanceof Boolean)
        {
            return vm.mirrorOf((boolean) value);
        }
        if (value instanceof Byte)
        {
            return vm.mirrorOf((byte) value);
        }
        if (value instanceof Character)
        {
            return vm.mirrorOf((char) value);
        }
        if (value instanceof Short)
        {
            return vm.mirrorOf((short) value);
        }
        if (value instanceof Integer)
        {
            return vm.mirrorOf((int) value);
        }
        if (value instanceof Long)
        {
            return vm.mirrorOf((long) value);
        }
        if (value instanceof Float)
        {
            return vm.mirrorOf((float) value);
        }
        return vm.mirrorOf((double) value);
    }

    /**
     * Sets where the program stops. A class that is not loaded yet gets its breakpoints before it runs.
     *
     * @param places the breakpoints, which replace the present ones
     */
    public synchronized void setBreakpoints(Collection<JvmPlace> places)
    {
        Set<JvmPlace> wanted = new HashSet<>(places);
        Set<JvmPlace> dropped = new HashSet<>(breakpoints.keySet());
        dropped.removeAll(wanted);
        dropped.forEach(place -> delete(breakpoints.remove(place)));

        Set<String> classes = wanted.stream().map(JvmPlace::getClassName).collect(Collectors.toSet());
        for (String name : Set.copyOf(awaitedClasses.keySet()))
        {
            if (!classes.contains(name))
            {
                delete(List.of(awaitedClasses.remove(name)));
            }
        }
        classes.forEach(name -> awaitedClasses.computeIfAbsent(name, this::await));

        for (JvmPlace place : wanted)
        {
            if (breakpoints.putIfAbsent(place, new ArrayList<>()) == null)
            {
                vm.classesByName(place.getClassName()).forEach(type -> install(type, place));
            }
        }
    }

    private ClassPrepareRequest await(String className)
    {
        ClassPrepareRequest request = vm.eventRequestManager().createClassPrepareRequest();
        request.addClassFilter(className);
        request.setSuspendPolicy(EventRequest.SUSPEND_EVENT_THREAD);
        request.enable();
        return request;
    }

    private synchronized void installIn(ReferenceType type)
    {
        breakpoints.keySet().stream().filter(place -> place.getClassName().equals(type.name())).forEach(place -> install(type, place));
    }

    private void install(ReferenceType type, JvmPlace place)
    {
        List<BreakpointRequest> requests = breakpoints.get(place);
        if (!type.isPrepared() || requests.stream().anyMatch(request -> request.location().declaringType().equals(type)))
        {
            return;
        }
        for (Method method : type.methodsByName(place.getMethodName(), place.getDescriptor()))
        {
            int offset = offsets.applyAsInt(place, method.bytecodes());
            Location location = offset < 0 ? null : method.locationOfCodeIndex(offset);
            if (location != null)
            {
                BreakpointRequest request = vm.eventRequestManager().createBreakpointRequest(location);
                request.setSuspendPolicy(suspendPolicy());
                request.enable();
                requests.add(request);
            }
        }
    }

    private int suspendPolicy()
    {
        return suspendAll ? EventRequest.SUSPEND_ALL : EventRequest.SUSPEND_EVENT_THREAD;
    }

    /**
     * Chooses what a breakpoint stops.
     *
     * @param all true to stop every thread, false for only the one that reached it
     */
    public synchronized void setSuspendAll(boolean all)
    {
        suspendAll = all;
        reinstallBreakpoints();
    }

    /** Tells the debugger that something else replaced code of the JVM, which makes the JVM forget the breakpoints in it. */
    public synchronized void codeReplaced()
    {
        if (!listed.isEmpty())
        {
            Map<Integer, JvmFrame> running = new HashMap<>();
            listed.forEach(frame -> running.put(listed.size() - running.size(), frame));
            replaced = running;
            threadOfReplaced = thread;
        }
        ClassCache.forget(vm);
        reinstallBreakpoints();
    }

    private void reinstallBreakpoints()
    {
        breakpoints.values().forEach(requests ->
        {
            delete(requests);
            requests.clear();
        });
        breakpoints.keySet().forEach(place -> vm.classesByName(place.getClassName()).forEach(type -> install(type, place)));
    }

    private void delete(List<? extends EventRequest> requests)
    {
        for (EventRequest request : requests)
        {
            try
            {
                vm.eventRequestManager().deleteEventRequest(request);
            }
            catch (VMDisconnectedException e)
            {
                breakpoints.clear();
                return;
            }
            catch (InternalException e)
            {
                if (e.errorCode() != NOT_FOUND)
                {
                    throw e;
                }
            }
        }
    }
}
