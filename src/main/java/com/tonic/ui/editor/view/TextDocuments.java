package com.tonic.ui.editor.view;

import com.tonic.ui.theme.JStudioTheme;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.Document;
import javax.swing.text.StyleContext;
import java.awt.FontMetrics;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;

import javax.swing.text.BadLocationException;

/** Fills the documents of text areas. For a long text this is better done before the text area gets the document, off the event thread. */
public final class TextDocuments
{

    private static final int LINE_LENGTH = 500;
    private static final int SPARE_LENGTH = 1_000_000;
    private static final int BROKEN_LENGTH = 5_000;
    private static final String WIDEST_LINE = "widestLine";
    private static final int FONT_SIZE = 12;
    private static final char LAST_LATIN = 0x24F;
    private static final String TAB = " ".repeat(5);

    private TextDocuments()
    {
    }

    /**
     * Puts a text into a document.
     *
     * @param text the text
     * @param syntaxStyle the syntax highlighting of the text area that shows it
     * @return the document
     */
    public static RSyntaxDocument create(String text, String syntaxStyle)
    {
        RSyntaxDocument document = new RSyntaxDocument(syntaxStyle);
        document.putProperty(WIDEST_LINE, widestLine(text));
        try
        {
            document.insertString(0, text, null);
            document.addDocumentListener(new ForgetsWidestLine());
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
        return document;
    }

    /**
     * Tells which line of a document is the widest.
     *
     * @param document the document
     * @return the line, or null if the document was not made here or was edited since
     */
    static String widestLineOf(Document document)
    {
        return (String) document.getProperty(WIDEST_LINE);
    }

    private static String widestLine(String text)
    {
        FontMetrics metrics = StyleContext.getDefaultStyleContext().getFontMetrics(JStudioTheme.getCodeFont(FONT_SIZE));
        String widest = "";
        double most = 0;
        for (int start = 0; start < text.length(); start = endOfLine(text, start) + 1)
        {
            int end = endOfLine(text, start);
            double width = width(text, start, end, metrics);
            if (width > most)
            {
                most = width;
                widest = text.substring(start, end);
            }
        }
        return widest;
    }

    private static double width(String text, int start, int end, FontMetrics metrics)
    {
        int columns = 0;
        for (int i = start; i < end; i++)
        {
            char c = text.charAt(i);
            if (c > LAST_LATIN)
            {
                return metrics.stringWidth(text.substring(start, end).replace("\t", TAB));
            }
            columns = c == '\t' ? (columns / TAB.length() + 1) * TAB.length() : columns + 1;
        }
        return (double) columns * metrics.charWidth(' ');
    }

    /**
     * Cuts the ends off long lines when a text has so many of them that a text area would be slow to measure it.
     *
     * @param text the text
     * @return the text itself, or one with as many lines whose cut lines end in the number of characters left out
     */
    static String cutLongLines(String text)
    {
        long excess = 0;
        for (int start = 0; start < text.length(); start = endOfLine(text, start) + 1)
        {
            excess += Math.max(0, endOfLine(text, start) - start - LINE_LENGTH);
        }
        if (excess <= SPARE_LENGTH)
        {
            return text;
        }

        StringBuilder cut = new StringBuilder();
        for (int start = 0; start < text.length(); start = endOfLine(text, start) + 1)
        {
            int end = endOfLine(text, start);
            int length = end - start;
            cut.append(text, start, Math.min(end, start + LINE_LENGTH));
            if (length > LINE_LENGTH)
            {
                cut.append(" ... (").append(length - LINE_LENGTH).append(" more characters)");
            }
            if (end < text.length())
            {
                cut.append('\n');
            }
        }
        return cut.toString();
    }

    /**
     * Breaks lines that are too long for a text area to draw quickly into several.
     *
     * @param text the text
     * @return the text itself, or one with line breaks added
     */
    public static String breakLongLines(String text)
    {
        StringBuilder broken = new StringBuilder();
        for (int start = 0; start < text.length(); start = endOfLine(text, start) + 1)
        {
            int end = endOfLine(text, start);
            int from = start;
            while (end - from > BROKEN_LENGTH)
            {
                broken.append(text, from, from + BROKEN_LENGTH).append('\n');
                from += BROKEN_LENGTH;
            }
            broken.append(text, from, end);
            if (end < text.length())
            {
                broken.append('\n');
            }
        }
        return broken.length() == text.length() ? text : broken.toString();
    }

    private static int endOfLine(String text, int start)
    {
        int end = text.indexOf('\n', start);
        return end < 0 ? text.length() : end;
    }

    /** Forgets which line is the widest once a document is edited. */
    private static final class ForgetsWidestLine implements DocumentListener
    {

        @Override
        public void insertUpdate(DocumentEvent e)
        {
            forget(e.getDocument());
        }

        @Override
        public void removeUpdate(DocumentEvent e)
        {
            forget(e.getDocument());
        }

        @Override
        public void changedUpdate(DocumentEvent e)
        {
        }

        private void forget(Document document)
        {
            document.putProperty(WIDEST_LINE, null);
        }
    }
}
