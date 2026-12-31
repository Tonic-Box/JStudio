package com.tonic.plugin.loader;

import com.tonic.plugin.annotations.JStudioPlugin;
import com.tonic.plugin.api.Plugin;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Loads the JStudioPlugin-annotated Plugin classes out of a jar through a new class loader that the caller owns and must close once the plugins are disposed. */
public final class JarPluginScanner
{

    private static final String CLASS_SUFFIX = ".class";
    /** The annotation as a class that carries it has it among its constants. */
    private static final String MARK = "L" + JStudioPlugin.class.getName().replace('.', '/') + ";";

    private JarPluginScanner()
    {
    }

    /** The class loader for a scanned jar, every plugin instantiated from it, and why the others were not, by class name. */
    @Getter
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class ScanResult
    {
        private final URLClassLoader loader;
        private final List<Plugin> plugins;
        private final Map<String, Throwable> failures;
    }

    /**
     * Loads and instantiates every annotated plugin in a jar; the loader stays open and passes to the caller, but is closed when the scan itself fails.
     *
     * @param jarFile the jar to scan
     * @param parent the parent of the new class loader, which delegates to it first
     * @return the loader, the plugins and the failures, all of which may be empty
     * @throws IOException if the jar cannot be opened or read
     */
    public static ScanResult scan(File jarFile, ClassLoader parent) throws IOException
    {
        List<String> marked = markedClasses(jarFile);
        URLClassLoader loader = new URLClassLoader(new URL[]{jarFile.toURI().toURL()}, parent);
        List<Plugin> plugins = new ArrayList<>();
        Map<String, Throwable> failures = new LinkedHashMap<>();
        for (String className : marked)
        {
            try
            {
                Class<?> type = loader.loadClass(className);
                if (type.isAnnotationPresent(JStudioPlugin.class))
                {
                    plugins.add(instantiate(type));
                }
            }
            catch (InvocationTargetException e)
            {
                failures.put(className, e.getCause());
            }
            catch (Exception | LinkageError e)
            {
                failures.put(className, e);
            }
        }
        return new ScanResult(loader, plugins, failures);
    }

    private static List<String> markedClasses(File jarFile) throws IOException
    {
        List<String> names = new ArrayList<>();
        try (JarFile jar = new JarFile(jarFile))
        {
            for (JarEntry entry : Collections.list(jar.entries()))
            {
                String path = entry.getName();
                if (path.endsWith(CLASS_SUFFIX) && !path.startsWith("META-INF/") && isMarked(jar, entry))
                {
                    names.add(path.substring(0, path.length() - CLASS_SUFFIX.length()).replace('/', '.'));
                }
            }
        }
        return names;
    }

    private static boolean isMarked(JarFile jar, JarEntry entry) throws IOException
    {
        try (InputStream in = jar.getInputStream(entry))
        {
            return new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains(MARK);
        }
    }

    private static Plugin instantiate(Class<?> type) throws ReflectiveOperationException
    {
        if (!Plugin.class.isAssignableFrom(type))
        {
            throw new ClassCastException(type.getName() + " is marked as a plugin but does not implement " + Plugin.class.getName());
        }
        Constructor<?> constructor = type.getDeclaredConstructor();
        constructor.setAccessible(true);
        return (Plugin) constructor.newInstance();
    }

    /**
     * Closes a class loader, ignoring I/O errors.
     *
     * @param loader the loader to close
     */
    public static void closeQuietly(URLClassLoader loader)
    {
        try
        {
            loader.close();
        }
        catch (IOException ignored)
        {
        }
    }
}
