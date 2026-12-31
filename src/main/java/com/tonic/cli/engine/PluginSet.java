package com.tonic.cli.engine;

import com.tonic.cli.InvalidInputException;
import com.tonic.plugin.api.Plugin;
import com.tonic.plugin.loader.JarPluginScanner;
import com.tonic.script.store.ScriptStore;
import com.tonic.util.Failures;

import java.io.File;
import java.io.IOException;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** The plugins of one run, from jars and scripts; closing it disposes them and releases their jars. */
final class PluginSet implements AutoCloseable
{

    private static final String JAR = ".jar";

    private final List<Plugin> plugins = new ArrayList<>();
    private final List<URLClassLoader> loaders = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();

    private PluginSet()
    {
    }

    /**
     * Loads the plugins of a jar, a script, or a directory of either.
     *
     * @param source the file or directory
     * @return the plugins, at least one
     * @throws InvalidInputException if there is no plugin that can be loaded
     */
    static PluginSet load(File source) throws InvalidInputException
    {
        InvalidInputException.requireExisting("Plugin", source);
        PluginSet set = new PluginSet();
        File[] files = source.isDirectory() ? source.listFiles((folder, name) -> isPluginFile(name)) : new File[]{source};
        if (files != null)
        {
            Arrays.sort(files);
            Arrays.stream(files).forEach(set::add);
        }
        if (set.plugins.isEmpty())
        {
            set.close();
            throw new InvalidInputException(set.problems.isEmpty() ? "No plugin found in " + source : String.join("\n", set.problems));
        }
        return set;
    }

    private static boolean isPluginFile(String name)
    {
        return name.toLowerCase(Locale.ROOT).endsWith(JAR) || ScriptStore.isScript(name);
    }

    private void add(File file)
    {
        try
        {
            if (!isPluginFile(file.getName()))
            {
                throw new IOException("a plugin is a jar or a script, with one of the extensions jar, " + String.join(", ", ScriptStore.EXTENSIONS));
            }
            if (ScriptStore.isScript(file.getName()))
            {
                plugins.add(new ScriptPlugin(file));
                return;
            }
            JarPluginScanner.ScanResult scanned = JarPluginScanner.scan(file, getClass().getClassLoader());
            loaders.add(scanned.getLoader());
            plugins.addAll(scanned.getPlugins());
            scanned.getFailures().forEach((className, failure) -> problems.add(file.getName() + ": " + className + " could not be loaded: " + Failures.describe(failure)));
        }
        catch (IOException | RuntimeException e)
        {
            problems.add(file.getName() + " could not be loaded: " + Failures.describe(e));
        }
    }

    /** @return the plugins, in the order of their file names */
    List<Plugin> getPlugins()
    {
        return Collections.unmodifiableList(plugins);
    }

    /** @return the plugins that could not be loaded, each with the reason */
    List<String> getProblems()
    {
        return Collections.unmodifiableList(problems);
    }

    @Override
    public void close()
    {
        for (Plugin plugin : plugins)
        {
            try
            {
                plugin.dispose();
            }
            catch (RuntimeException | LinkageError e)
            {
                System.err.println("A plugin was not disposed cleanly: " + Failures.describe(e));
            }
        }
        loaders.forEach(JarPluginScanner::closeQuietly);
    }
}
