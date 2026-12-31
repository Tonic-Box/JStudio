package com.tonic.ui.editor.source;

import com.tonic.ui.theme.JStudioTheme;

import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import javax.swing.text.BadLocationException;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Lays the hints of a line out one after another behind its text and paints them. */
final class RuntimeHintOverlay
{

    private static final int HINT_FONT_SIZE = 11;
    private static final int END_OF_LINE_GAP = 24;
    private static final int SEPARATOR = 14;

    private List<RuntimeHint> hints = List.of();

    void setHints(List<RuntimeHint> hints)
    {
        this.hints = hints;
    }

    RuntimeHint hintAt(Point point)
    {
        return hints.stream().filter(hint -> hint.bounds != null && hint.bounds.contains(point)).findFirst().orElse(null);
    }

    void paint(Graphics2D graphics, RSyntaxTextArea textArea)
    {
        if (hints.isEmpty())
        {
            return;
        }
        layOut(textArea);
        Font font = JStudioTheme.getCodeFont(HINT_FONT_SIZE);
        int ascent = textArea.getFontMetrics(textArea.getFont()).getAscent();
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setFont(font);
        for (RuntimeHint hint : hints)
        {
            if (hint.bounds != null)
            {
                graphics.setColor(hint.variable.hasParts() ? JStudioTheme.getAccent() : JStudioTheme.getTextSecondary());
                graphics.drawString(hint.text, hint.bounds.x, hint.bounds.y + ascent);
            }
        }
    }

    int requiredWidth(RSyntaxTextArea textArea)
    {
        layOut(textArea);
        return hints.stream().filter(hint -> hint.bounds != null).mapToInt(hint -> hint.bounds.x + hint.bounds.width).max().orElse(0);
    }

    private void layOut(RSyntaxTextArea textArea)
    {
        FontMetrics metrics = textArea.getFontMetrics(JStudioTheme.getCodeFont(HINT_FONT_SIZE));
        Map<Integer, Integer> ends = new HashMap<>();
        for (RuntimeHint hint : hints)
        {
            Rectangle text = boundsOfLine(textArea, hint.line - 1);
            hint.bounds = null;
            if (text != null)
            {
                int start = ends.containsKey(hint.line) ? ends.get(hint.line) + SEPARATOR : text.x + END_OF_LINE_GAP;
                hint.bounds = new Rectangle(start, text.y, metrics.stringWidth(hint.text), text.height);
                ends.put(hint.line, start + hint.bounds.width);
            }
        }
    }

    private static Rectangle boundsOfLine(RSyntaxTextArea textArea, int line)
    {
        if (line >= textArea.getLineCount())
        {
            return null;
        }
        try
        {
            Rectangle2D end = textArea.modelToView2D(Math.max(textArea.getLineEndOffset(line) - 1, textArea.getLineStartOffset(line)));
            return end == null ? null : end.getBounds();
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
