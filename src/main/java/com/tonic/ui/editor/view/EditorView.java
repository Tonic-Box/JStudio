package com.tonic.ui.editor.view;

/** The contract every editor tab content view exposes, so the editor tab can drive whichever view is current without casting; implementations are panels. */
public interface EditorView
{

    /** Gets what the view shows, unless it has it already. */
    void refresh();

    /** Drops what the view shows and gets it again, once the view is on screen. */
    void reload();

    /** Shows the class as it is after it, or one it refers to, was changed. Anything the user typed in the view is kept. */
    default void showChange()
    {
        reload();
    }

    /** Copies the current selection, if any, to the system clipboard. */
    void copySelection();

    /**
     * Gets the selected text.
     *
     * @return the selection, or null when there is none or the view has no text
     */
    String getSelectedText();

    /**
     * Moves the caret to a line.
     *
     * @param line the 1-based line number
     */
    void goToLine(int line);

    /** Opens the view's find panel, if it has one. */
    void showFindDialog();

    /**
     * Scrolls to and selects the first occurrence of a text, where supported.
     *
     * @param text the text to find
     */
    void scrollToText(String text);

    /**
     * Highlights a line, or moves the caret there when the view cannot highlight.
     *
     * @param line the 1-based line number
     */
    void highlightLine(int line);

    /**
     * Sets the font size of the view's text.
     *
     * @param size the font size in points
     */
    void setFontSize(int size);

    /**
     * Turns word wrap on or off, where applicable.
     *
     * @param enabled whether to wrap
     */
    void setWordWrap(boolean enabled);
}
