package com.tonic.ui.editor.source;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** A name at a place in Java source, with what the text around it tells about it. */
@Getter(AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
final class SourceName
{

    private static final String REFERENCE = "::";

    private final String text;

    /** The line of the name, counted from 1. */
    private final int line;

    /** The names before this one that dots connect it with, with the dots between them, or an empty text. */
    private final String qualifier;

    /** Whether something comes before the name that it belongs to, such as an object or a class. */
    private final boolean qualified;

    /** Whether the name is followed by the arguments of a call, or is that of a method reference. */
    private final boolean called;

    /** Whether an object of the named class is created here. */
    private final boolean created;

    /**
     * Reads the name around an offset.
     *
     * @param source the text
     * @param offset an offset in or beside the name
     * @return the name, or null when there is none
     */
    static SourceName at(String source, int offset)
    {
        if (offset < 0 || offset > source.length())
        {
            return null;
        }
        int start = startOf(source, offset);
        int end = offset;
        while (end < source.length() && Character.isJavaIdentifierPart(source.charAt(end)))
        {
            end++;
        }
        if (start == end)
        {
            return null;
        }

        int first = start;
        while (first > 1 && source.charAt(first - 1) == '.' && Character.isJavaIdentifierPart(source.charAt(first - 2)))
        {
            first = startOf(source, first - 1);
        }
        String qualifier = first == start ? "" : source.substring(first, start - 1);
        boolean referred = source.startsWith(REFERENCE, start - REFERENCE.length());
        boolean qualified = referred || start > 0 && source.charAt(start - 1) == '.';
        boolean annotates = first > 0 && source.charAt(first - 1) == '@';
        boolean called = referred || !annotates && end < source.length() && source.charAt(end) == '(';
        boolean created = source.startsWith("new ", first - "new ".length());
        int line = 1 + (int) source.substring(0, start).chars().filter(character -> character == '\n').count();
        return new SourceName(source.substring(start, end), line, qualifier, qualified, called, created);
    }

    private static int startOf(String source, int end)
    {
        int start = end;
        while (start > 0 && Character.isJavaIdentifierPart(source.charAt(start - 1)))
        {
            start--;
        }
        return start;
    }
}
