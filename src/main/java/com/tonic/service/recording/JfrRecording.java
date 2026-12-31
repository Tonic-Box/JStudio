package com.tonic.service.recording;

import com.tonic.live.value.TypeNames;
import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import jdk.jfr.consumer.RecordedClass;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordingFile;
import lombok.Getter;

import java.io.File;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** What a Flight Recorder recording tells about a program, under the names the project uses. */
public final class JfrRecording
{

    /** Stands for the callers of a stack that was too deep to be recorded whole. */
    public static final MemberName LEFT_OUT = new MemberName("", "(callers left out)", "()V");

    private static final String LOCKS = "java.util.concurrent.locks.";
    private static final String UNKNOWN = "(unknown)";

    private final Renames toProject;
    private Instant firstEnd = Instant.MAX;
    private Instant lastEnd = Instant.MIN;
    private final Profile types = new Profile();
    /** Where the program computed. A thread that waits in native code is not counted. */
    @Getter
    private final Profile cpu = new Profile();
    private final Map<MemberName, MethodSamples> methods = new LinkedHashMap<>();
    /** What was allocated, in bytes, by the class of the objects. The JVM records the memory a thread takes for its next objects along with the first of them, so the total is close and the share of a class is an estimate. */
    @Getter
    private final Profile allocations = new Profile();
    /** How long threads waited for a lock another one held, in nanoseconds, by the class of the lock. */
    @Getter
    private final Profile contention = new Profile();
    /** How long threads waited for something else, such as work to do, in nanoseconds, by the class of the object they waited on. */
    @Getter
    private final Profile waiting = new Profile();
    private final Profile throwables = new Profile();
    private final Profile errors = new Profile();

    private JfrRecording(Renames toProject)
    {
        this.toProject = toProject;
    }

    /**
     * Reads a recording.
     *
     * @param file the recording
     * @param toProject leads from the names in the recording to those of the project
     * @return what it tells
     * @throws IOException if the file cannot be read as a recording
     */
    public static JfrRecording read(File file, Renames toProject) throws IOException
    {
        JfrRecording recording = new JfrRecording(toProject);
        try (RecordingFile events = new RecordingFile(file.toPath()))
        {
            while (events.hasMoreEvents())
            {
                recording.add(events.readEvent());
            }
        }
        return recording;
    }

    private void add(RecordedEvent event)
    {
        String type = event.getEventType().getName();
        types.add(type, List.of(), 1);
        Instant end = event.getEndTime();
        firstEnd = end.isBefore(firstEnd) ? end : firstEnd;
        lastEnd = end.isAfter(lastEnd) ? end : lastEnd;

        switch (type)
        {
            case "jdk.ExecutionSample":
                addSample(callsOf(event));
                break;
            case "jdk.ObjectAllocationInNewTLAB":
                allocations.add(classIn(event, "objectClass"), callsOf(event), event.getLong("tlabSize"));
                break;
            case "jdk.ObjectAllocationOutsideTLAB":
                allocations.add(classIn(event, "objectClass"), callsOf(event), event.getLong("allocationSize"));
                break;
            case "jdk.JavaMonitorEnter":
                contention.add(classIn(event, "monitorClass"), callsOf(event), event.getDuration().toNanos());
                break;
            case "jdk.JavaMonitorWait":
                waiting.add(classIn(event, "monitorClass"), callsOf(event), event.getDuration().toNanos());
                break;
            case "jdk.ThreadPark":
                String parkedOn = classIn(event, "parkedClass");
                Profile parked = parkedOn.startsWith(LOCKS) && !parkedOn.endsWith("ConditionObject") ? contention : waiting;
                parked.add(parkedOn, callsOf(event), event.getDuration().toNanos());
                break;
            case "jdk.JavaExceptionThrow":
                throwables.add(classIn(event, "thrownClass"), List.of(), 1);
                break;
            case "jdk.JavaErrorThrow":
                errors.add(classIn(event, "thrownClass"), List.of(), 1);
                break;
            default:
                break;
        }
    }

    private void addSample(List<MemberName> calls)
    {
        MemberName innermost = calls.isEmpty() ? LEFT_OUT : calls.get(calls.size() - 1);
        cpu.add(innermost.getName(), calls, 1);
        new HashSet<>(calls).stream().filter(method -> !method.equals(LEFT_OUT)).forEach(method -> methods.computeIfAbsent(method, MethodSamples::new).add(method.equals(innermost)));
    }

    /** Lists the calls that led to an event, the outermost first. */
    private List<MemberName> callsOf(RecordedEvent event)
    {
        RecordedStackTrace stack = event.getStackTrace();
        if (stack == null)
        {
            return List.of();
        }
        List<MemberName> calls = new ArrayList<>();
        for (RecordedFrame frame : stack.getFrames())
        {
            if (frame.isJavaFrame() && frame.getMethod() != null && frame.getMethod().getType() != null)
            {
                calls.add(toProject.memberAfter(new MemberName(TypeNames.internal(frame.getMethod().getType().getName()), frame.getMethod().getName(), frame.getMethod().getDescriptor())));
            }
        }
        if (stack.isTruncated())
        {
            calls.add(LEFT_OUT);
        }
        Collections.reverse(calls);
        return calls;
    }

    private String classIn(RecordedEvent event, String field)
    {
        RecordedClass type = event.hasField(field) ? event.getClass(field) : null;
        if (type == null)
        {
            return UNKNOWN;
        }
        String name = type.getName().replace('.', '/');
        int dimensions = name.lastIndexOf('[') + 1;
        if (dimensions == 0)
        {
            return toProject.classAfter(name).replace('/', '.');
        }
        String element = name.substring(dimensions);
        String elementName = element.startsWith("L") ? toProject.classAfter(element.substring(1, element.length() - 1)).replace('/', '.') : TypeNames.simple(element);
        return elementName + "[]".repeat(dimensions);
    }

    /**
     * Returns the time from the first event to the last.
     *
     * @return the time, or zero for an empty recording
     */
    public Duration getDuration()
    {
        return types.isEmpty() ? Duration.ZERO : Duration.between(firstEnd, lastEnd);
    }

    /**
     * Returns the number of events.
     *
     * @return the events of all types
     */
    public long getEventCount()
    {
        return types.getWeight();
    }

    /**
     * Returns the events by their type.
     *
     * @return a new list, the most frequent types first
     */
    public List<Tally> getEventTypes()
    {
        return types.getTallies();
    }

    /**
     * Returns the methods the CPU samples were taken in.
     *
     * @return a new list, those that computed the most themselves first
     */
    public List<MethodSamples> getHotMethods()
    {
        return methods.values().stream().sorted(Comparator.comparingLong(MethodSamples::getSelf).thenComparingLong(MethodSamples::getTotal).reversed()).collect(Collectors.toList());
    }

    /**
     * Returns the exceptions and errors that were created.
     *
     * @return a new list by their class, the most frequent first
     */
    public List<Tally> getThrowables()
    {
        Map<String, Tally> byClass = new LinkedHashMap<>();
        throwables.getTallies().forEach(tally -> byClass.put(tally.getName(), tally));
        errors.getTallies().forEach(tally -> byClass.put(tally.getName(), tally));
        return byClass.values().stream().sorted(Comparator.comparingLong(Tally::getCount).reversed()).collect(Collectors.toList());
    }
}
