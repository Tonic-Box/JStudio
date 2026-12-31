package com.tonic.ui.editor.hex;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.nio.charset.StandardCharsets;

/** Finds bytes that are given as hexadecimal digits, or else as text. */
final class HexSearch
{

    private final byte[] numbers;
    private final byte[] characters;

    /**
     * Reads what to find.
     *
     * @param text pairs of hexadecimal digits, with or without blanks between them, or any other text
     */
    HexSearch(String text)
    {
        numbers = parse(text);
        characters = text.getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] parse(String text)
    {
        String digits = text.replaceAll("\\s+", "");
        if (!digits.matches("([0-9A-Fa-f]{2})+"))
        {
            return new byte[0];
        }
        byte[] parsed = new byte[digits.length() / 2];
        for (int i = 0; i < parsed.length; i++)
        {
            parsed[i] = (byte) Integer.parseInt(digits.substring(2 * i, 2 * i + 2), 16);
        }
        return parsed;
    }

    /**
     * Finds the next place, starting over at the beginning when there is none further on.
     *
     * @param bytes where to look
     * @param from the offset to start at
     * @return the place: that of the numbers if they are anywhere, else that of the text, whose upper and lower case letters count as the same
     */
    Match findIn(byte[] bytes, int from)
    {
        Match match = find(bytes, numbers, from, false);
        return match.isEmpty() ? find(bytes, characters, from, true) : match;
    }

    private static Match find(byte[] bytes, byte[] wanted, int from, boolean ignoreCase)
    {
        if (wanted.length == 0)
        {
            return Match.NONE;
        }
        int end = bytes.length - wanted.length + 1;
        int start = indexOf(bytes, wanted, from, end, ignoreCase);
        start = start < 0 ? indexOf(bytes, wanted, 0, Math.min(from, end), ignoreCase) : start;
        return start < 0 ? Match.NONE : new Match(start, wanted.length);
    }

    private static int indexOf(byte[] bytes, byte[] wanted, int from, int end, boolean ignoreCase)
    {
        for (int start = from; start < end; start++)
        {
            if (matches(bytes, wanted, start, ignoreCase))
            {
                return start;
            }
        }
        return -1;
    }

    private static boolean matches(byte[] bytes, byte[] wanted, int start, boolean ignoreCase)
    {
        for (int i = 0; i < wanted.length; i++)
        {
            byte found = bytes[start + i];
            if (found != wanted[i] && !(ignoreCase && Character.toLowerCase(found) == Character.toLowerCase(wanted[i])))
            {
                return false;
            }
        }
        return true;
    }

    /** Where bytes were found. */
    @Getter
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    static final class Match
    {

        private static final Match NONE = new Match(-1, 0);

        private final int start;
        private final int length;

        /**
         * Tells whether they were not found.
         *
         * @return true if they are nowhere
         */
        boolean isEmpty()
        {
            return length == 0;
        }
    }
}
