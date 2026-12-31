package com.tonic.ui.console;

import com.tonic.service.LogLevel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.Color;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** Colored text that grows at its end and keeps only its newest part, however much is written to it. It stays at the end while the caret is there. */
public final class OutputPane extends JTextPane
{
    private static final int MOST_CHARACTERS = 500_000;
    private static final int REMOVED_AT_ONCE = 50_000;
    private static final int SHOWN_AT_ONCE = 50_000;

    private final transient Deque<Piece> waiting = new ArrayDeque<>();
    private int waitingCharacters;
    private boolean clearing;

    /** Text in one color. */
    private static final class Piece
    {
        private final String text;
        private final Color color;

        private Piece(String text, Color color)
        {
            this.text = text;
            this.color = color;
        }
    }

    /** Creates an empty pane that the user can copy from. */
    public OutputPane()
    {
        setEditable(false);
        setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_CODE));
    }

    /**
     * Writes text at the end; may be called from any thread.
     *
     * @param text the text
     * @param color its color
     */
    public void append(String text, Color color)
    {
        if (text.isEmpty())
        {
            return;
        }
        synchronized (waiting)
        {
            if (waiting.isEmpty())
            {
                SwingUtilities.invokeLater(this::showWaiting);
            }
            for (int start = 0; start < text.length(); start += SHOWN_AT_ONCE)
            {
                waiting.add(new Piece(text.substring(start, Math.min(text.length(), start + SHOWN_AT_ONCE)), color));
            }
            waitingCharacters += text.length();
            while (waitingCharacters > MOST_CHARACTERS && waiting.size() > 1)
            {
                waitingCharacters -= waiting.remove().text.length();
            }
        }
    }

    /**
     * Writes a line in the color of its level; may be called from any thread.
     *
     * @param level how serious it is
     * @param text the text
     */
    public void appendLine(LogLevel level, String text)
    {
        append(text + "\n", colorOf(level));
    }

    private static Color colorOf(LogLevel level)
    {
        switch (level)
        {
            case DEBUG:
                return JStudioTheme.getTextSecondary();
            case WARN:
                return JStudioTheme.getWarning();
            case ERROR:
                return JStudioTheme.getError();
            default:
                return JStudioTheme.getTextPrimary();
        }
    }

    /** Removes all text, also what was written and is not shown yet; may be called from any thread. */
    public void clear()
    {
        synchronized (waiting)
        {
            waiting.clear();
            waitingCharacters = 0;
            clearing = true;
        }
        if (SwingUtilities.isEventDispatchThread())
        {
            showWaiting();
        }
        else
        {
            SwingUtilities.invokeLater(this::showWaiting);
        }
    }

    private boolean takeClearing()
    {
        synchronized (waiting)
        {
            boolean taken = clearing;
            clearing = false;
            return taken;
        }
    }

    /** Takes as much as can be shown without holding up the window, and leaves the rest for the next turn. */
    private List<Piece> takeWaiting()
    {
        synchronized (waiting)
        {
            List<Piece> pieces = new ArrayList<>();
            int characters = 0;
            while (!waiting.isEmpty() && characters < SHOWN_AT_ONCE)
            {
                Piece piece = waiting.remove();
                characters += piece.text.length();
                pieces.add(piece);
            }
            waitingCharacters -= characters;
            if (!waiting.isEmpty())
            {
                SwingUtilities.invokeLater(this::showWaiting);
            }
            return pieces;
        }
    }

    private void showWaiting()
    {
        if (takeClearing())
        {
            setText("");
        }
        StyledDocument document = getStyledDocument();
        boolean following = getCaretPosition() == document.getLength();
        try
        {
            for (Piece piece : takeWaiting())
            {
                SimpleAttributeSet style = new SimpleAttributeSet();
                StyleConstants.setForeground(style, piece.color);
                document.insertString(document.getLength(), piece.text, style);
            }
            if (document.getLength() > MOST_CHARACTERS)
            {
                document.remove(0, document.getLength() - MOST_CHARACTERS + REMOVED_AT_ONCE);
            }
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
        if (following)
        {
            setCaretPosition(document.getLength());
        }
    }
}
