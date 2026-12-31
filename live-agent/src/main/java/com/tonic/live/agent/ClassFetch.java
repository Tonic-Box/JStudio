package com.tonic.live.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;

/** Reads the current bytecode of loaded classes, which the JVM only shows to a transformer as it is asked to transform them again. Each transformation is made to fail once the bytecode is seen, because one that succeeds installs the class anew, even when it is unchanged: the JVM then drops its breakpoints and compiled code. */
final class ClassFetch implements ClassFileTransformer
{
    private static final byte[] NO_CLASS_FILE = new byte[4];

    private final Instrumentation instrumentation;
    private final Thread thread = Thread.currentThread();
    private final Map<Class<?>, byte[]> files = new IdentityHashMap<>();
    private final Map<Class<?>, String> errors = new IdentityHashMap<>();

    private ClassFetch(Instrumentation instrumentation)
    {
        this.instrumentation = instrumentation;
    }

    static ClassFetch run(Instrumentation instrumentation, Collection<Class<?>> classes)
    {
        ClassFetch fetch = new ClassFetch(instrumentation);
        instrumentation.addTransformer(fetch, true);
        try
        {
            classes.forEach(fetch::read);
        }
        finally
        {
            instrumentation.removeTransformer(fetch);
        }
        return fetch;
    }

    /** The class file, or null when it could not be read. */
    byte[] getFile(Class<?> type)
    {
        return files.get(type);
    }

    String getError(Class<?> type)
    {
        return errors.get(type);
    }

    private void read(Class<?> type)
    {
        String error = "The JVM did not give its bytecode";
        try
        {
            instrumentation.retransformClasses(type);
        }
        catch (Exception | LinkageError | InternalError e)
        {
            error = RequestException.describe(e);
        }
        if (!files.containsKey(type))
        {
            errors.put(type, error);
        }
    }

    @Override
    public byte[] transform(ClassLoader loader, String name, Class<?> redefined, ProtectionDomain domain, byte[] file)
    {
        if (redefined == null || Thread.currentThread() != thread)
        {
            return null;
        }
        files.put(redefined, file.clone());
        return NO_CLASS_FILE;
    }
}
