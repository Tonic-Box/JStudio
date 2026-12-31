package com.tonic.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows characters that cannot be seen as escapes. A name can hold characters that turn the direction of the text around, and some of them break the layout of labels. */
public final class VisibleText
{

    private static final Pattern LINE_PART = Pattern.compile("[^\n\t]+");

    private VisibleText()
    {
    }

    /**
     * Makes the characters of a text visible, by the rule the listings of YABR follow.
     *
     * @param text the text, or null
     * @return the text with Unicode escapes in place of what cannot be seen, except for line breaks and tabs, and empty for null
     */
    public static String of(String text)
    {
        return text == null ? "" : LINE_PART.matcher(text).replaceAll(part -> Matcher.quoteReplacement(com.tonic.yabr.util.VisibleText.of(part.group())));
    }
}
