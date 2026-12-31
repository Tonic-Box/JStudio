package com.tonic.ui.editor.view;

import java.awt.FontMetrics;
import java.awt.font.FontRenderContext;
import java.util.HashMap;
import java.util.Map;

/** Font metrics that measure a text with characters outside Latin only once, as such a text is slow to lay out. */
final class CachedFontMetrics extends FontMetrics
{

    private static final int MAX_TEXTS = 20_000;
    private static final char LAST_FAST = 0xFF;

    private final transient FontMetrics metrics;
    private final Map<String, Integer> widths = new HashMap<>();

    CachedFontMetrics(FontMetrics metrics)
    {
        super(metrics.getFont());
        this.metrics = metrics;
    }

    @Override
    public int charsWidth(char[] data, int offset, int length)
    {
        for (int i = offset; i < offset + length; i++)
        {
            if (data[i] > LAST_FAST)
            {
                return width(new String(data, offset, length));
            }
        }
        return metrics.charsWidth(data, offset, length);
    }

    private int width(String text)
    {
        Integer known = widths.get(text);
        if (known != null)
        {
            return known;
        }

        if (widths.size() == MAX_TEXTS)
        {
            widths.clear();
        }
        int width = metrics.stringWidth(text);
        widths.put(text, width);
        return width;
    }

    @Override
    public int stringWidth(String text)
    {
        return charsWidth(text.toCharArray(), 0, text.length());
    }

    @Override
    public int charWidth(char character)
    {
        return metrics.charWidth(character);
    }

    @Override
    public int charWidth(int codePoint)
    {
        return metrics.charWidth(codePoint);
    }

    @Override
    public int[] getWidths()
    {
        return metrics.getWidths();
    }

    @Override
    public int getAscent()
    {
        return metrics.getAscent();
    }

    @Override
    public int getDescent()
    {
        return metrics.getDescent();
    }

    @Override
    public int getLeading()
    {
        return metrics.getLeading();
    }

    @Override
    public int getHeight()
    {
        return metrics.getHeight();
    }

    @Override
    public int getMaxAdvance()
    {
        return metrics.getMaxAdvance();
    }

    @Override
    public FontRenderContext getFontRenderContext()
    {
        return metrics.getFontRenderContext();
    }
}
