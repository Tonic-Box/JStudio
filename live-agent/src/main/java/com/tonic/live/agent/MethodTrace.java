package com.tonic.live.agent;

import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.TraceHook;
import com.tonic.live.protocol.TracedCalls;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Runs classes with code that reports the calls of chosen methods, until they get their own code back. */
final class MethodTrace
{
    /** The one that traced code reports to. */
    private static final AtomicReference<MethodTrace> ACTIVE = new AtomicReference<>();

    private final Instrumentation instrumentation;
    private final LoadedClasses classes;
    private final Consumer<TracedCalls> reports;
    private final Set<String> traced = new HashSet<>();
    private Class<?> hook;
    private CallRecorder recorder;

    MethodTrace(Instrumentation instrumentation, LoadedClasses classes, Consumer<TracedCalls> reports)
    {
        this.instrumentation = instrumentation;
        this.classes = classes;
        this.reports = reports;
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_TRACE, this::trace);
        handlers.put(LiveProtocol.MSG_UNTRACE, (request, reply) -> untrace(request.list(WireReader::string)));
    }

    private void trace(WireReader request, WireWriter reply) throws Exception
    {
        start(request.bytes(), request.i32());
        List<ClassBytes> refused = new ArrayList<>();
        for (ClassBytes code : request.list(ClassBytes::read))
        {
            try
            {
                run(code);
                traced.add(code.getInternalName());
            }
            catch (Exception | LinkageError | InternalError e)
            {
                refused.add(ClassBytes.failed(code.getInternalName(), RequestException.describe(e)));
            }
        }
        stopIfDone();
        reply.list(refused, ClassBytes::write);
    }

    private void start(byte[] hookFile, int mostInSecond) throws ReflectiveOperationException, RequestException
    {
        if (recorder == null)
        {
            hook = findHook(hookFile);
            if (!ACTIVE.compareAndSet(null, this))
            {
                throw new RequestException("Another JStudio traces methods of this program");
            }
            recorder = new CallRecorder(reports);
            connect(recorder);
        }
        recorder.setMostInSecond(mostInSecond);
    }

    private static Class<?> findHook(byte[] file) throws IllegalAccessException
    {
        try
        {
            return Class.forName(TraceHook.CLASS_NAME.replace('/', '.'), true, null);
        }
        catch (ClassNotFoundException e)
        {
            return MethodHandles.privateLookupIn(Object.class, MethodHandles.lookup()).defineClass(file);
        }
    }

    private void connect(CallRecorder to) throws ReflectiveOperationException
    {
        connect(to, TraceHook.STARTED, TraceHook.STARTED_DESCRIPTOR);
        connect(to, TraceHook.RETURNED, TraceHook.RETURNED_DESCRIPTOR);
        connect(to, TraceHook.THREW, TraceHook.THREW_DESCRIPTOR);
    }

    /** Traced code may still run when nothing is traced any more, as a method that does not end; it then reports to no one. */
    private void connect(CallRecorder to, String name, String descriptor) throws ReflectiveOperationException
    {
        MethodType type = MethodType.fromMethodDescriptorString(descriptor, null);
        MethodHandle receiver = to == null ? MethodHandles.empty(type) : MethodHandles.lookup().bind(to, name, type);
        hook.getField(name).set(null, receiver);
    }

    private void run(ClassBytes code) throws Exception
    {
        Class<?> type = classes.find(code.getInternalName());
        if (Reflection.isPlatform(type))
        {
            throw new RequestException("Classes of Java itself cannot be traced, as the tracing uses them");
        }
        Replacement replacement = new Replacement(type, code.getBytes());
        instrumentation.addTransformer(replacement, true);
        try
        {
            instrumentation.retransformClasses(type);
        }
        finally
        {
            instrumentation.removeTransformer(replacement);
        }
    }

    /** Lets classes run their own code again, which the JVM has kept. */
    private void untrace(List<String> names) throws Exception
    {
        try
        {
            for (String name : names)
            {
                if (traced.remove(name))
                {
                    instrumentation.retransformClasses(classes.find(name));
                }
            }
        }
        finally
        {
            stopIfDone();
        }
    }

    private void stopIfDone() throws ReflectiveOperationException
    {
        if (traced.isEmpty() && recorder != null)
        {
            connect(null);
            recorder.close();
            recorder = null;
            ACTIVE.set(null);
        }
    }

    void close()
    {
        for (String name : List.copyOf(traced))
        {
            try
            {
                untrace(List.of(name));
            }
            catch (Exception | LinkageError | InternalError e)
            {
                System.err.println("[JStudio] " + name.replace('/', '.') + " is still traced: " + e);
            }
        }
    }

    /** Gives a class other code as it is transformed again. */
    private static final class Replacement implements ClassFileTransformer
    {
        private final Thread thread = Thread.currentThread();
        private final Class<?> type;
        private final byte[] code;

        private Replacement(Class<?> type, byte[] code)
        {
            this.type = type;
            this.code = code;
        }

        @Override
        public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] file)
        {
            return redefined == type && Thread.currentThread() == thread ? code : null;
        }
    }
}
