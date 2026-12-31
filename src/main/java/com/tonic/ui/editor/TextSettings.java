package com.tonic.ui.editor;

import com.tonic.ui.StatusBar;
import com.tonic.util.Settings;

/** How the text of every editor looks: its size, whether it wraps and what is shown in between. */
public final class TextSettings
{
    private static final int SMALLEST = 8;
    private static final int LARGEST = 32;
    private static final int NORMAL = 13;
    private static final int STEP = 2;

    private final EditorPanel editor;
    private final StatusBar statusBar;

    /**
     * Creates the settings of an editor.
     *
     * @param editor the editor
     * @param statusBar is told what was changed
     */
    public TextSettings(EditorPanel editor, StatusBar statusBar)
    {
        this.editor = editor;
        this.statusBar = statusBar;
    }

    /** Makes the text two points larger. */
    public void increaseFontSize()
    {
        setFontSize(Math.min(LARGEST, editor.getFontSize() + STEP));
    }

    /** Makes the text two points smaller. */
    public void decreaseFontSize()
    {
        setFontSize(Math.max(SMALLEST, editor.getFontSize() - STEP));
    }

    /** Gives the text its normal size again. */
    public void resetFontSize()
    {
        setFontSize(NORMAL);
    }

    private void setFontSize(int size)
    {
        editor.setFontSize(size);
        statusBar.setMessage("Font size: " + size);
    }

    /** Turns word wrap on or off. */
    public void toggleWordWrap()
    {
        boolean on = !editor.isWordWrap();
        editor.setWordWrap(on);
        statusBar.setMessage("Word wrap " + (on ? "enabled" : "disabled"));
    }

    /** Turns the usage counts above members on or off, and remembers it. */
    public void toggleUsageCounts()
    {
        boolean on = !Settings.getInstance().isUsageLensEnabled();
        Settings.getInstance().setUsageLensEnabled(on);
        editor.setUsageLensEnabled(on);
        statusBar.setMessage("Usage counts " + (on ? "enabled" : "disabled"));
    }

    /** Leaves annotations out of the decompiled source, or shows them again. */
    public void toggleAnnotations()
    {
        boolean omit = !editor.isOmitAnnotations();
        editor.setOmitAnnotations(omit);
        statusBar.setMessage("Annotations " + (omit ? "hidden" : "shown"));
    }
}
