package com.tonic.util;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.prefs.Preferences;
import java.util.stream.Collectors;

/** The application's persisted settings, stored in the user Preferences node for this package. */
public class Settings
{

    /** The most calls of a traced method that can be asked for in a second. */
    public static final int MOST_TRACED_CALLS_PER_SECOND = 20_000;

    private static final String PREF_WINDOW_X = "window.x";
    private static final String PREF_WINDOW_Y = "window.y";
    private static final String PREF_WINDOW_WIDTH = "window.width";
    private static final String PREF_WINDOW_HEIGHT = "window.height";
    private static final String PREF_WINDOW_MAXIMIZED = "window.maximized";

    private static final String PREF_FONT_SIZE = "editor.fontSize";
    private static final String PREF_FONT_FAMILY = "editor.fontFamily";
    private static final String PREF_WORD_WRAP = "editor.wordWrap";
    private static final String PREF_USAGE_LENS = "editor.usageLens";
    private static final String PREF_LAST_DIR = "file.lastDirectory";

    private static final String PREF_THEME = "appearance.theme";
    private static final String PREF_DEBUG_SUSPEND_ALL = "debug.suspendAll";
    private static final String PREF_TRACED_CALLS = "trace.callsPerSecond";

    private static final String PREF_UPDATE_CHECK = "update.checkOnStartup";
    private static final String PREF_UPDATE_SKIPPED = "update.skippedVersion";

    private static final String PREF_DEADCODE_PUBLIC = "deadcode.publicEntryPoints";
    private static final String PREF_DEADCODE_KEEP = "deadcode.keepList";
    private static final String PREF_DEADCODE_SKIP = "deadcode.skipList";

    private static final String PREF_RUN_ARGS = "run.programArgs";
    private static final String PREF_RUN_VMOPTS = "run.vmOptions";
    private static final String PREF_RUN_WORKDIR = "run.workingDir";
    private static final String PREF_RUN_JDK = "run.jdkHome";

    private static final String PREF_PLUGINS_DISABLED = "plugins.disabled";

    private static final String PREF_VM_CALL_DEPTH = "vm.callDepth";
    private static final String PREF_VM_INSTRUCTIONS = "vm.instructions";
    private static final int DEFAULT_VM_CALL_DEPTH = 1000;
    private static final long DEFAULT_VM_INSTRUCTIONS = 10_000_000;

    private static Settings instance;
    private final Preferences prefs;

    private Settings()
    {
        prefs = Preferences.userNodeForPackage(Settings.class);
    }

    /**
     * Returns the shared settings, creating it on first use.
     *
     * @return the shared settings
     */
    public static synchronized Settings getInstance()
    {
        if (instance == null)
        {
            instance = new Settings();
        }
        return instance;
    }

    /**
     * Reads where the window was when it was last closed unmaximized.
     *
     * @return its bounds, or null if none are saved
     */
    public Rectangle getWindowBounds()
    {
        if (prefs.get(PREF_WINDOW_X, null) == null || prefs.get(PREF_WINDOW_Y, null) == null)
        {
            return null;
        }
        return new Rectangle(prefs.getInt(PREF_WINDOW_X, 0), prefs.getInt(PREF_WINDOW_Y, 0), prefs.getInt(PREF_WINDOW_WIDTH, 0), prefs.getInt(PREF_WINDOW_HEIGHT, 0));
    }

    /**
     * Saves where the window is while it is not maximized.
     *
     * @param bounds its bounds
     */
    public void setWindowBounds(Rectangle bounds)
    {
        prefs.putInt(PREF_WINDOW_X, bounds.x);
        prefs.putInt(PREF_WINDOW_Y, bounds.y);
        prefs.putInt(PREF_WINDOW_WIDTH, bounds.width);
        prefs.putInt(PREF_WINDOW_HEIGHT, bounds.height);
    }

    /**
     * Reads whether the window was saved maximized.
     *
     * @return whether the window is maximized, false by default
     */
    public boolean isWindowMaximized()
    {
        return prefs.getBoolean(PREF_WINDOW_MAXIMIZED, false);
    }

    /**
     * Saves whether the window was saved maximized.
     *
     * @param maximized whether the window is maximized
     */
    public void setWindowMaximized(boolean maximized)
    {
        prefs.putBoolean(PREF_WINDOW_MAXIMIZED, maximized);
    }

    /**
     * Reads the editor font size.
     *
     * @return the font size, 13 by default
     */
    public int getFontSize()
    {
        return prefs.getInt(PREF_FONT_SIZE, 13);
    }

    /**
     * Saves the editor font size.
     *
     * @param size the size in points
     */
    public void setFontSize(int size)
    {
        prefs.putInt(PREF_FONT_SIZE, size);
    }

    /**
     * Reads the editor font family.
     *
     * @return the font family, or empty for the default font
     */
    public String getFontFamily()
    {
        return prefs.get(PREF_FONT_FAMILY, "");
    }

    /**
     * Saves the editor font family.
     *
     * @param family the family, or null for the default font
     */
    public void setFontFamily(String family)
    {
        prefs.put(PREF_FONT_FAMILY, family != null ? family : "");
    }

    /**
     * Reads whether the editor wraps long lines.
     *
     * @return whether word wrap is on, false by default
     */
    public boolean isWordWrapEnabled()
    {
        return prefs.getBoolean(PREF_WORD_WRAP, false);
    }

    /**
     * Saves whether the editor wraps long lines.
     *
     * @param enabled whether to wrap
     */
    public void setWordWrapEnabled(boolean enabled)
    {
        prefs.putBoolean(PREF_WORD_WRAP, enabled);
    }

    /**
     * Reads whether the editor shows usage counts above declarations.
     *
     * @return whether the usage lens is on, true by default
     */
    public boolean isUsageLensEnabled()
    {
        return prefs.getBoolean(PREF_USAGE_LENS, true);
    }

    /**
     * Saves whether the editor shows usage counts above declarations.
     *
     * @param enabled whether to show it
     */
    public void setUsageLensEnabled(boolean enabled)
    {
        prefs.putBoolean(PREF_USAGE_LENS, enabled);
    }

    /**
     * Reads the last directory used in a file chooser.
     *
     * @return the directory, the user's home by default
     */
    public String getLastDirectory()
    {
        return prefs.get(PREF_LAST_DIR, System.getProperty("user.home"));
    }

    /**
     * Saves the last directory used in a file chooser.
     *
     * @param dir the directory, or null to clear it
     */
    public void setLastDirectory(String dir)
    {
        putOrRemove(PREF_LAST_DIR, dir);
    }

    /**
     * Reads whether dead code analysis treats public members as entry points.
     *
     * @return whether public members are entry points, false by default
     */
    public boolean isDeadCodePublicEntryPoints()
    {
        return prefs.getBoolean(PREF_DEADCODE_PUBLIC, false);
    }

    /**
     * Saves whether dead code analysis treats public members as entry points.
     *
     * @param v whether to treat them as entry points
     */
    public void setDeadCodePublicEntryPoints(boolean v)
    {
        prefs.putBoolean(PREF_DEADCODE_PUBLIC, v);
    }

    /**
     * Reads the dead code analysis keep list.
     *
     * @return the keep list text, or empty
     */
    public String getDeadCodeKeepList()
    {
        return prefs.get(PREF_DEADCODE_KEEP, "");
    }

    /**
     * Saves the dead code analysis keep list.
     *
     * @param v the keep list text, or null to clear it
     */
    public void setDeadCodeKeepList(String v)
    {
        prefs.put(PREF_DEADCODE_KEEP, v != null ? v : "");
    }

    /**
     * Reads the dead code analysis skip list.
     *
     * @return the skip list text, or empty
     */
    public String getDeadCodeSkipList()
    {
        return prefs.get(PREF_DEADCODE_SKIP, "");
    }

    /**
     * Saves the dead code analysis skip list.
     *
     * @param v the skip list text, or null to clear it
     */
    public void setDeadCodeSkipList(String v)
    {
        prefs.put(PREF_DEADCODE_SKIP, v != null ? v : "");
    }

    /**
     * Reads the ids of GUI plugins the user has disabled.
     *
     * @return the ids in saved order, empty if none
     */
    public Set<String> getDisabledPlugins()
    {
        String raw = prefs.get(PREF_PLUGINS_DISABLED, "");
        if (raw.isEmpty())
        {
            return new LinkedHashSet<>();
        }
        return Arrays.stream(raw.split("\n"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Saves the ids of GUI plugins the user has disabled.
     *
     * @param ids the ids, or null for none
     */
    public void setDisabledPlugins(Set<String> ids)
    {
        prefs.put(PREF_PLUGINS_DISABLED, ids == null ? "" : String.join("\n", ids));
    }

    /**
     * Reads the program arguments for Run.
     *
     * @return the arguments, or empty
     */
    public String getRunProgramArgs()
    {
        return prefs.get(PREF_RUN_ARGS, "");
    }

    /**
     * Saves the program arguments for Run.
     *
     * @param v the arguments, or null to clear them
     */
    public void setRunProgramArgs(String v)
    {
        prefs.put(PREF_RUN_ARGS, v != null ? v : "");
    }

    /**
     * Reads the JVM options for Run.
     *
     * @return the options, or empty
     */
    public String getRunVmOptions()
    {
        return prefs.get(PREF_RUN_VMOPTS, "");
    }

    /**
     * Saves the JVM options for Run.
     *
     * @param v the options, or null to clear them
     */
    public void setRunVmOptions(String v)
    {
        prefs.put(PREF_RUN_VMOPTS, v != null ? v : "");
    }

    /**
     * Reads the working directory for Run.
     *
     * @return the directory, or empty if unset
     */
    public String getRunWorkingDir()
    {
        return prefs.get(PREF_RUN_WORKDIR, "");
    }

    /**
     * Saves the working directory for Run.
     *
     * @param v the directory, or null to clear it
     */
    public void setRunWorkingDir(String v)
    {
        prefs.put(PREF_RUN_WORKDIR, v != null ? v : "");
    }

    /**
     * Reads the JDK home for Run.
     *
     * @return the JDK home, or empty if unset
     */
    public String getRunJdkHome()
    {
        return prefs.get(PREF_RUN_JDK, "");
    }

    /**
     * Saves the JDK home for Run.
     *
     * @param v the JDK home, or null to clear it
     */
    public void setRunJdkHome(String v)
    {
        prefs.put(PREF_RUN_JDK, v != null ? v : "");
    }

    /**
     * Reads the UI theme name.
     *
     * @return the theme name, jstudio-dark by default
     */
    public String getTheme()
    {
        return prefs.get(PREF_THEME, "jstudio-dark");
    }

    /**
     * Saves the UI theme name.
     *
     * @param themeName the theme name, or null to return to the default
     */
    public void setTheme(String themeName)
    {
        putOrRemove(PREF_THEME, themeName);
    }

    private void putOrRemove(String key, String value)
    {
        if (value == null)
        {
            prefs.remove(key);
        }
        else
        {
            prefs.put(key, value);
        }
    }

    /**
     * Reads whether a breakpoint suspends all threads rather than one.
     *
     * @return whether all threads suspend, true by default
     */
    public boolean isDebuggerSuspendAll()
    {
        return prefs.getBoolean(PREF_DEBUG_SUSPEND_ALL, true);
    }

    /**
     * Saves whether a breakpoint suspends all threads rather than one.
     *
     * @param enabled whether to suspend all threads
     */
    public void setDebuggerSuspendAll(boolean enabled)
    {
        prefs.putBoolean(PREF_DEBUG_SUSPEND_ALL, enabled);
    }

    /**
     * Reads how many calls of traced methods are reported in a second.
     *
     * @return the most calls of each method, 100 by default
     */
    public int getTracedCallsPerSecond()
    {
        return Math.max(1, Math.min(MOST_TRACED_CALLS_PER_SECOND, prefs.getInt(PREF_TRACED_CALLS, 100)));
    }

    /**
     * Saves how many calls of traced methods are reported in a second.
     *
     * @param most the most calls of each method
     */
    public void setTracedCallsPerSecond(int most)
    {
        prefs.putInt(PREF_TRACED_CALLS, most);
    }

    /**
     * Reads whether updates are checked on startup.
     *
     * @return whether the startup check is on, true by default
     */
    public boolean isUpdateCheckEnabled()
    {
        return prefs.getBoolean(PREF_UPDATE_CHECK, true);
    }

    /**
     * Saves whether updates are checked on startup.
     *
     * @param enabled whether to check
     */
    public void setUpdateCheckEnabled(boolean enabled)
    {
        prefs.putBoolean(PREF_UPDATE_CHECK, enabled);
    }

    /**
     * Reads the update version the user chose to skip.
     *
     * @return the skipped version, or empty
     */
    public String getSkippedVersion()
    {
        return prefs.get(PREF_UPDATE_SKIPPED, "");
    }

    /**
     * Saves the update version the user chose to skip.
     *
     * @param version the version, or null to clear it
     */
    public void setSkippedVersion(String version)
    {
        prefs.put(PREF_UPDATE_SKIPPED, version != null ? version : "");
    }

    /**
     * Reads how deep calls may nest in the bytecode VM.
     *
     * @return the most activations, 1000 unless it was changed
     */
    public int getVmCallDepth()
    {
        return prefs.getInt(PREF_VM_CALL_DEPTH, DEFAULT_VM_CALL_DEPTH);
    }

    /**
     * Saves how deep calls may nest in the bytecode VM.
     *
     * @param callDepth the most activations
     */
    public void setVmCallDepth(int callDepth)
    {
        prefs.putInt(PREF_VM_CALL_DEPTH, callDepth);
    }

    /**
     * Reads how many instructions one run in the bytecode VM may take.
     *
     * @return the most instructions, ten million unless it was changed
     */
    public long getVmInstructions()
    {
        return prefs.getLong(PREF_VM_INSTRUCTIONS, DEFAULT_VM_INSTRUCTIONS);
    }

    /**
     * Saves how many instructions one run in the bytecode VM may take.
     *
     * @param instructions the most instructions
     */
    public void setVmInstructions(long instructions)
    {
        prefs.putLong(PREF_VM_INSTRUCTIONS, instructions);
    }
}
