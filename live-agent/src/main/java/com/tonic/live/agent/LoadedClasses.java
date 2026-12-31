package com.tonic.live.agent;

import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.LoadedClass;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import java.io.IOException;
import java.lang.instrument.ClassDefinition;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.ref.WeakReference;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** The classes of the target. Where several class loaders have a class of the same name, the one that was met first stands for the name in every request. */
final class LoadedClasses
{

    private static final int LARGEST_REPLY = 32 << 20;

    private final Instrumentation instrumentation;
    private final Consumer<ClassBytes> loads;
    private final Map<String, WeakReference<Class<?>>> chosen = new HashMap<>();
    private ClassFileTransformer capture;

    LoadedClasses(Instrumentation instrumentation, Consumer<ClassBytes> loads)
    {
        this.instrumentation = instrumentation;
        this.loads = loads;
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_LIST_CLASSES, this::list);
        handlers.put(LiveProtocol.MSG_GET_CLASSES, this::fetch);
        handlers.put(LiveProtocol.MSG_REDEFINE_CLASS, this::redefine);
        handlers.put(LiveProtocol.MSG_SET_CAPTURE_LOADS, (request, reply) -> setCapture(request.bool()));
    }

    void close()
    {
        setCapture(false);
    }

    static boolean isAgentClass(Class<?> type)
    {
        return type.getName().startsWith("com.tonic.live.") || type.getClassLoader() instanceof SnippetLoader;
    }

    /** Lists the classes that have a name of their own: neither arrays and primitives nor the classes the JVM hides. */
    Stream<Class<?>> all()
    {
        return Stream.<Class<?>>of(instrumentation.getAllLoadedClasses()).filter(type -> !type.isArray() && !type.isPrimitive() && type.getName().indexOf('/') < 0 && !isAgentClass(type));
    }

    synchronized Class<?> find(String internalName) throws RequestException
    {
        String name = internalName.replace('/', '.');
        if (chosen(name) == null)
        {
            all().forEach(this::choose);
        }
        Class<?> type = chosen(name);
        if (type == null)
        {
            throw new RequestException(name + " is not loaded in the target");
        }
        return type;
    }

    private Class<?> chosen(String name)
    {
        WeakReference<Class<?>> type = chosen.get(name);
        return type == null ? null : type.get();
    }

    private void choose(Class<?> type)
    {
        if (chosen(type.getName()) == null)
        {
            chosen.put(type.getName(), new WeakReference<>(type));
        }
    }

    private synchronized void list(WireReader request, WireWriter reply)
    {
        Map<Class<?>, Integer> loaders = new LinkedHashMap<>();
        all().forEach(type ->
        {
            choose(type);
            loaders.merge(chosen(type.getName()), 1, Integer::sum);
        });
        List<LoadedClass> classes = new ArrayList<>();
        loaders.forEach((type, count) -> classes.add(new LoadedClass(type.getName().replace('.', '/'), type.getModifiers(), Reflection.isPlatform(type), count)));
        reply.list(classes, LoadedClass::write);
    }

    private void fetch(WireReader request, WireWriter reply) throws IOException
    {
        List<String> names = request.list(WireReader::string);
        Map<String, Class<?>> found = new HashMap<>();
        Map<String, String> errors = new HashMap<>();
        for (String name : names)
        {
            try
            {
                found.put(name, find(name));
            }
            catch (RequestException e)
            {
                errors.put(name, e.getMessage());
            }
        }
        ClassFetch fetch = ClassFetch.run(instrumentation, found.values());
        List<ClassBytes> classes = new ArrayList<>();
        int size = 0;
        for (String name : names)
        {
            byte[] file = fetch.getFile(found.get(name));
            if (size > 0 && file != null && size + file.length > LARGEST_REPLY)
            {
                break;
            }
            size += file == null ? 0 : file.length;
            classes.add(file != null ? ClassBytes.of(name, file) : ClassBytes.failed(name, errors.getOrDefault(name, fetch.getError(found.get(name)))));
        }
        reply.list(classes, ClassBytes::write);
    }

    private void redefine(WireReader request, WireWriter reply) throws Exception
    {
        Class<?> type = find(request.string());
        try
        {
            instrumentation.redefineClasses(new ClassDefinition(type, request.bytes()));
        }
        catch (UnsupportedOperationException e)
        {
            throw new RequestException("The JVM only accepts changed method bodies: " + e.getMessage());
        }
    }

    private void setCapture(boolean on)
    {
        if (on && capture == null)
        {
            capture = new LoadCapture();
            instrumentation.addTransformer(capture);
        }
        else if (!on && capture != null)
        {
            instrumentation.removeTransformer(capture);
            capture = null;
        }
    }

    /** Reports the classes that are being loaded, apart from those of the Java platform. */
    private final class LoadCapture implements ClassFileTransformer
    {
        @Override
        public byte[] transform(Module module, ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] file)
        {
            boolean ofAgent = loader instanceof SnippetLoader || name != null && name.startsWith("com/tonic/live/");
            if (redefined == null && !ofAgent && !Reflection.isPlatform(module, loader))
            {
                loads.accept(ClassBytes.of(name == null ? "" : name, file.clone()));
            }
            return null;
        }
    }
}
