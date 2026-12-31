package com.tonic.service.debug;

import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParser;

import java.util.ArrayList;
import java.util.List;

/** How values of a debugged program are written, the same for every kind of program. */
public final class DebugValues
{
    private static final int LONGEST_TEXT = 1000;
    private static final int MOST_ELEMENTS = 100;

    private DebugValues()
    {
    }

    /** Reads a run of elements of an array. */
    @FunctionalInterface
    public interface ElementReader
    {
        /**
         * Reads elements.
         *
         * @param start the index of the first
         * @param count how many
         * @return the elements, named by their index
         */
        List<Variable> read(int start, int count);
    }

    /**
     * Writes a value that is no object.
     *
     * @param value a boxed primitive, a string or null
     * @return the value the way Java writes it
     */
    public static String plain(Object value)
    {
        return ValueParser.describe(value, LONGEST_TEXT);
    }

    /**
     * Writes an object.
     *
     * @param descriptor the type of the object
     * @param id the number that tells it from others
     * @return its type and number
     */
    public static String object(String descriptor, long id)
    {
        return TypeNames.simple(descriptor) + "@" + Long.toHexString(id);
    }

    /**
     * Writes an array.
     *
     * @param descriptor the type of the array
     * @param length the number of its elements
     * @return its element type and length
     */
    public static String array(String descriptor, int length)
    {
        String name = TypeNames.simple(descriptor);
        int brackets = name.indexOf("[]");
        return name.substring(0, brackets) + "[" + length + "]" + name.substring(brackets + 2);
    }

    /**
     * Writes an array of characters with its text.
     *
     * @param length the number of characters
     * @param start the first of them
     * @return the length and the text
     */
    public static String characters(int length, String start)
    {
        return "char[" + length + "] " + ValueParser.describe(length > start.length() ? start + "..." : start, LONGEST_TEXT);
    }

    /**
     * Names an element of an array.
     *
     * @param index its index
     * @return the name
     */
    public static String elementName(int index)
    {
        return "[" + index + "]";
    }

    /**
     * Lists the elements of an array, those of a long one in groups that are read when they are opened.
     *
     * @param length the number of elements
     * @param reader reads the elements
     * @return the elements or the groups
     */
    public static List<Variable> elements(int length, ElementReader reader)
    {
        return elements(0, length, reader);
    }

    private static List<Variable> elements(int start, int end, ElementReader reader)
    {
        int count = end - start;
        if (count <= MOST_ELEMENTS)
        {
            return reader.read(start, count);
        }
        int size = MOST_ELEMENTS;
        while (count > (long) size * MOST_ELEMENTS)
        {
            size *= MOST_ELEMENTS;
        }
        List<Variable> groups = new ArrayList<>();
        for (int from = start; from < end; from += size)
        {
            int first = from;
            int next = Math.min(end, from + size);
            groups.add(new Variable("[" + first + ".." + (next - 1) + "]", null, "", "", null, () -> elements(first, next, reader), null));
        }
        return groups;
    }
}
