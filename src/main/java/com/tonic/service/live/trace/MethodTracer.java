package com.tonic.service.live.trace;

import com.tonic.event.EventBus;
import com.tonic.event.events.LiveCodeReplacedEvent;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.ClassBytes;
import com.tonic.model.MemberName;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MissingClassPolicy;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import lombok.Getter;

/** Has a JVM report the calls of chosen methods. Their classes run with a little more code meanwhile. All names are those the JVM knows. */
public final class MethodTracer
{
    private final LiveSession session;
    private final Map<String, Set<MemberName>> traced = new LinkedHashMap<>();
    /** Also the code of methods that are traced no more, as one that was called before may still run. */
    private final Map<MemberName, List<TracedCode>> codes = new ConcurrentHashMap<>();
    /** The traced methods, in the order they were chosen class by class. */
    @Getter
    private volatile List<MemberName> methods = List.of();
    private int mostInSecond;

    /**
     * Creates a tracer that traces nothing yet.
     *
     * @param session the connection to the JVM
     */
    public MethodTracer(LiveSession session)
    {
        this.session = session;
    }

    /**
     * Traces more methods. It waits for the JVM.
     *
     * @param methods the methods
     * @param most the most calls of each method to report in a second
     * @return why some of the methods are not traced; empty when all are
     * @throws IOException if the JVM cannot be asked or refuses to trace
     */
    public synchronized Map<MemberName, String> trace(Collection<MemberName> methods, int most) throws IOException
    {
        mostInSecond = most;
        Map<String, Set<MemberName>> wanted = new LinkedHashMap<>();
        for (MemberName method : methods)
        {
            wanted.computeIfAbsent(method.getOwner(), owner -> new LinkedHashSet<>(traced.getOrDefault(owner, Set.of()))).add(method);
        }
        return run(wanted);
    }

    /**
     * Sets how much is reported.
     *
     * @param most the most calls of each method to report in a second
     * @throws IOException if the JVM cannot be told
     */
    public synchronized void setMostInSecond(int most) throws IOException
    {
        mostInSecond = most;
        if (!traced.isEmpty())
        {
            session.trace(TracedClass.createHook(), most, List.of());
        }
    }

    /**
     * Traces methods no more. It waits for the JVM.
     *
     * @param methods the methods
     * @throws IOException if the JVM cannot be told
     */
    public synchronized void stop(Collection<MemberName> methods) throws IOException
    {
        Map<String, Set<MemberName>> kept = new LinkedHashMap<>();
        for (MemberName method : methods)
        {
            if (traced.getOrDefault(method.getOwner(), Set.of()).contains(method))
            {
                kept.computeIfAbsent(method.getOwner(), owner -> new LinkedHashSet<>(traced.get(owner))).remove(method);
            }
        }
        List<String> done = kept.keySet().stream().filter(owner -> kept.get(owner).isEmpty()).collect(Collectors.toList());
        done.forEach(kept::remove);
        try
        {
            if (!done.isEmpty())
            {
                session.untrace(done);
                done.forEach(traced::remove);
            }
        }
        finally
        {
            changed();
        }
        if (!kept.isEmpty())
        {
            run(kept);
        }
    }

    /**
     * Traces the methods of classes again whose code was replaced, which ends the tracing.
     *
     * @param classNames the internal names of the classes
     * @return why some of the methods are not traced any more; empty when all are
     * @throws IOException if the JVM cannot be asked
     */
    public synchronized Map<MemberName, String> resume(Collection<String> classNames) throws IOException
    {
        Map<String, Set<MemberName>> wanted = new LinkedHashMap<>(traced);
        wanted.keySet().retainAll(classNames);
        return wanted.isEmpty() ? Map.of() : run(wanted);
    }

    /**
     * Finds the traced code that a method runs with.
     *
     * @param method the method
     * @param running its bytecode in the JVM
     * @return the code, or null if this is not the code of a traced method
     */
    public TracedCode find(MemberName method, byte[] running)
    {
        return codes.getOrDefault(method, List.of()).stream().filter(code -> code.isRunAs(running)).findFirst().orElse(null);
    }

    private Map<MemberName, String> run(Map<String, Set<MemberName>> wanted) throws IOException
    {
        Map<MemberName, String> refused = new LinkedHashMap<>();
        List<ClassBytes> files = new ArrayList<>();
        Map<String, TracedClass> classes = new LinkedHashMap<>();
        for (Map.Entry<String, Set<MemberName>> each : wanted.entrySet())
        {
            try
            {
                TracedClass made = add(each.getKey(), each.getValue());
                refused.putAll(made.getRefused());
                if (!made.getMethods().isEmpty())
                {
                    classes.put(each.getKey(), made);
                    files.add(ClassBytes.of(each.getKey(), made.getFile()));
                }
            }
            catch (IOException | RuntimeException e)
            {
                refuse(each.getValue(), Failures.describe(e), refused);
            }
        }
        classes.forEach((name, made) -> made.getMethods().forEach(this::remember));
        try
        {
            for (ClassBytes failure : files.isEmpty() ? List.<ClassBytes>of() : session.trace(TracedClass.createHook(), mostInSecond, files))
            {
                refuse(classes.remove(failure.getInternalName()).getMethods().keySet(), failure.getError(), refused);
            }
            classes.forEach((name, made) -> traced.put(name, new LinkedHashSet<>(made.getMethods().keySet())));
        }
        finally
        {
            changed();
        }
        return refused;
    }

    private void changed()
    {
        methods = traced.values().stream().flatMap(Set::stream).collect(Collectors.toUnmodifiableList());
        EventBus.getInstance().post(new LiveCodeReplacedEvent(this));
    }

    private void remember(MemberName method, TracedCode code)
    {
        List<TracedCode> known = codes.computeIfAbsent(method, key -> new CopyOnWriteArrayList<>());
        if (known.stream().noneMatch(earlier -> earlier.isRunAs(code.getTracedCode())))
        {
            known.add(code);
        }
    }

    private static void refuse(Collection<MemberName> methods, String reason, Map<MemberName, String> refused)
    {
        methods.forEach(method -> refused.put(method, reason));
    }

    private TracedClass add(String className, Set<MemberName> methods) throws IOException
    {
        try (ClassPool pool = ClassPool.builder().library(this::findLoaded).missingClasses(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS).build())
        {
            return new TracedClass(pool.loadClass(session.fetchClassBytes(className)), methods);
        }
    }

    /** Reads a class that the code of a traced one is about; what the JVM has not loaded is assumed to extend Object only. */
    private byte[] findLoaded(String className)
    {
        try
        {
            return session.fetchClassBytes(className);
        }
        catch (IOException e)
        {
            return null;
        }
    }
}
