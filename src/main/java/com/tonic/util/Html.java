package com.tonic.util;

import java.awt.Color;

/** Makes text fit for the HTML that labels and tooltips can show. */
public final class Html
{

    private Html()
    {
    }

    /**
     * Escapes what HTML would read as markup, and what cannot be seen.
     *
     * @param text the text, or null
     * @return the text as HTML, empty for null
     */
    public static String escape(String text)
    {
        return VisibleText.of(text).replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    /**
     * Writes a color as style sheets do.
     *
     * @param color the color
     * @return a number sign and six hexadecimal digits
     */
    public static String color(Color color)
    {
        return String.format("#%06x", color.getRGB() & 0xffffff);
    }
}
