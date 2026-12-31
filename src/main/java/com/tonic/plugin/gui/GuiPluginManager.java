package com.tonic.plugin.gui;

import com.tonic.plugin.api.Plugin;
import com.tonic.plugin.api.PluginInfo;
import com.tonic.plugin.api.PluginLogger;
import com.tonic.plugin.api.ui.Registration;
import com.tonic.plugin.api.ui.UiPlugin;
import com.tonic.plugin.context.MapPluginConfig;
import com.tonic.plugin.context.PluginContextImpl;
import com.tonic.plugin.context.PluginLoggerImpl;
import com.tonic.plugin.loader.JarPluginScanner;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.util.Failures;
import com.tonic.util.JStudioPaths;
import com.tonic.util.Settings;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.stream.Collectors;

/** The singleton that loads, activates and manages GUI plugins from ~/.jstudio/plugins, with one class loader per jar; discovery runs off the EDT and everything else on it. */
public final class GuiPluginManager
{

    private static final GuiPluginManager INSTANCE = new GuiPluginManager();

    private MainFrame frame;
    private final List<LoadedPlugin> loaded = new ArrayList<>();

    private GuiPluginManager()
    {
    }

    /** @return the shared manager */
    public static GuiPluginManager getInstance()
    {
        return INSTANCE;
    }

    /**
     * Returns the plugins directory, creating it when absent.
     *
     * @return the plugins folder under ~/.jstudio
     */
    public File pluginsDir()
    {
        File dir = JStudioPaths.pluginsDir().toFile();
        if (!dir.exists())
        {
            dir.mkdirs();
        }
        return dir;
    }

    /**
     * Returns the tracked plugins, for the manager UI.
     *
     * @return a new list, including ones that failed to load
     */
    public List<LoadedPlugin> getPlugins()
    {
        return new ArrayList<>(loaded);
    }

    /**
     * Reads the plugin jars on a background thread, then registers and activates the plugins on the EDT; later calls do nothing.
     *
     * @param mainFrame the main window the plugins contribute to
     */
    public void bootstrap(MainFrame mainFrame)
    {
        if (this.frame != null)
        {
            return;
        }
        this.frame = mainFrame;
        scan(this::discover, () ->
        {
        });
    }

    /** Tears down every enabled plugin and closes every class loader; called on the EDT at exit. */
    public void shutdown()
    {
        unload(new ArrayList<>(loaded));
    }

    /**
     * Removes a plugin from the persisted disabled set and activates it when it is a UI plugin; call on the EDT.
     *
     * @param lp the plugin to enable
     */
    public void enable(LoadedPlugin lp)
    {
        Set<String> disabled = Settings.getInstance().getDisabledPlugins();
        disabled.remove(lp.info.getId());
        Settings.getInstance().setDisabledPlugins(disabled);
        if (lp.isUi())
        {
            activate(lp);
        }
        else
        {
            lp.state = LoadedPlugin.State.NOT_UI;
        }
    }

    /**
     * Removes a plugin's contributions, disposes it and adds it to the persisted disabled set, keeping its classes loaded; call on the EDT.
     *
     * @param lp the plugin to disable
     */
    public void disable(LoadedPlugin lp)
    {
        if (lp.state == LoadedPlugin.State.ENABLED)
        {
            teardown(lp);
        }
        lp.state = LoadedPlugin.State.DISABLED;
        Set<String> disabled = Settings.getInstance().getDisabledPlugins();
        disabled.add(lp.info.getId());
        Settings.getInstance().setDisabledPlugins(disabled);
    }

    /**
     * Tears down every plugin from the same jar, closes its class loader and reads the jar again on a background thread; call on the EDT.
     *
     * @param lp a plugin from the jar to reload
     * @param done called on the EDT once the plugins are back
     */
    public void reload(LoadedPlugin lp, Runnable done)
    {
        File jar = lp.jar;
        unload(loaded.stream().filter(plugin -> plugin.jar.equals(jar)).collect(Collectors.toList()));
        scan(() -> List.of(new ScannedJar(jar)), done);
    }

    /**
     * Tears everything down, closes all class loaders and reads the plugins directory again on a background thread; call on the EDT.
     *
     * @param done called on the EDT once the plugins are back
     */
    public void reloadAll(Runnable done)
    {
        unload(new ArrayList<>(loaded));
        scan(this::discover, done);
    }

    private void scan(Callable<List<ScannedJar>> work, Runnable done)
    {
        SwingWorkers.run(work, scanned ->
        {
            scanned.forEach(this::register);
            done.run();
        }, failure ->
        {
            ConsoleLogService.getInstance().error("The plugins could not be read", failure);
            done.run();
        });
    }

    private void unload(List<LoadedPlugin> plugins)
    {
        for (LoadedPlugin lp : plugins)
        {
            if (lp.state == LoadedPlugin.State.ENABLED)
            {
                teardown(lp);
            }
        }
        loaded.removeAll(plugins);
        plugins.stream().map(lp -> lp.loader).filter(Objects::nonNull).distinct().forEach(JarPluginScanner::closeQuietly);
    }

    private List<ScannedJar> discover()
    {
        File[] jars = pluginsDir().listFiles((folder, name) -> name.toLowerCase(Locale.ROOT).endsWith(".jar"));
        return jars == null ? List.of() : Arrays.stream(jars).sorted().map(ScannedJar::new).collect(Collectors.toList());
    }

    private void register(ScannedJar scanned)
    {
        unload(loaded.stream().filter(plugin -> plugin.jar.equals(scanned.jar)).collect(Collectors.toList()));
        if (scanned.result == null)
        {
            loaded.add(failed(scanned, scanned.jar.getName(), scanned.failure));
            return;
        }
        scanned.result.getFailures().forEach((className, failure) -> loaded.add(failed(scanned, className, failure)));
        if (scanned.result.getPlugins().isEmpty() && scanned.result.getFailures().isEmpty())
        {
            JarPluginScanner.closeQuietly(scanned.result.getLoader());
            loaded.add(failed(scanned, scanned.jar.getName(), new IOException("This jar has no class that is marked with @JStudioPlugin.")));
        }
        for (Plugin plugin : scanned.result.getPlugins())
        {
            try
            {
                register(scanned, plugin, plugin.getInfo());
            }
            catch (Throwable t)
            {
                loaded.add(failed(scanned, plugin.getClass().getName(), t));
            }
        }
    }

    private void register(ScannedJar scanned, Plugin plugin, PluginInfo info)
    {
        boolean hasUi = plugin instanceof UiPlugin;
        LoadedPlugin lp = new LoadedPlugin(scanned.jar, info, scanned.result.getLoader(), plugin, hasUi ? LoadedPlugin.State.DISABLED : LoadedPlugin.State.NOT_UI);
        loaded.add(lp);
        if (hasUi && !Settings.getInstance().getDisabledPlugins().contains(info.getId()))
        {
            activate(lp);
        }
    }

    private static LoadedPlugin failed(ScannedJar scanned, String name, Throwable failure)
    {
        PluginInfo info = PluginInfo.builder().name(name).version("").build();
        LoadedPlugin lp = new LoadedPlugin(scanned.jar, info, scanned.result == null ? null : scanned.result.getLoader(), null, LoadedPlugin.State.ERROR);
        lp.error = failure;
        ConsoleLogService.getInstance().error("The plugin " + name + " of " + scanned.jar.getName() + " could not be loaded: " + Failures.describe(failure));
        return lp;
    }

    private void activate(LoadedPlugin lp)
    {
        lp.contributions.clear();
        PluginInfo info = lp.info;
        PluginLogger logger = new PluginLoggerImpl(info.getName(), ConsoleLogService.getInstance()::log, false);
        File exportDir = new File(new File(pluginsDir(), info.getId()), "export");
        PluginContextImpl context = new PluginContextImpl(info.getId(), ProjectService.getInstance()::getCurrentProject, logger, MapPluginConfig.load(info.getId(), Map.of()), exportDir);
        JStudioHostImpl host = new JStudioHostImpl(frame, info, context, lp.contributions);
        try
        {
            lp.plugin.init(context);
            ((UiPlugin) lp.plugin).start(host);
            lp.state = LoadedPlugin.State.ENABLED;
            lp.error = null;
        }
        catch (Throwable t)
        {
            lp.state = LoadedPlugin.State.ERROR;
            lp.error = t;
            ConsoleLogService.getInstance().error("The plugin " + info.getName() + " could not be started", t);
            teardown(lp);
        }
    }

    private void teardown(LoadedPlugin lp)
    {
        List<Registration> regs = lp.contributions;
        for (int i = regs.size() - 1; i >= 0; i--)
        {
            try
            {
                regs.get(i).remove();
            }
            catch (Throwable t)
            {
                ConsoleLogService.getInstance().error("The plugin " + lp.info.getName() + " could not be unloaded cleanly", t);
            }
        }
        regs.clear();
        if (lp.plugin != null)
        {
            try
            {
                lp.plugin.dispose();
            }
            catch (Throwable t)
            {
                ConsoleLogService.getInstance().error("The plugin " + lp.info.getName() + " could not be unloaded cleanly", t);
            }
        }
    }

    private static final class ScannedJar
    {
        private final File jar;
        private JarPluginScanner.ScanResult result;
        private Throwable failure;

        private ScannedJar(File jar)
        {
            this.jar = jar;
            try
            {
                result = JarPluginScanner.scan(jar, GuiPluginManager.class.getClassLoader());
            }
            catch (IOException | RuntimeException | LinkageError e)
            {
                failure = e;
            }
        }
    }
}
