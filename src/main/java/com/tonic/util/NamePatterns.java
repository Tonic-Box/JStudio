package com.tonic.util;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Patterns for class and member names in which a star stands for any text and everything else for itself. */
public final class NamePatterns
{

    private NamePatterns()
    {
    }

    /**
     * Compiles a pattern for member names.
     *
     * @param pattern the pattern
     * @return the compiled pattern, to be matched against the whole name
     */
    public static Pattern forMembers(String pattern)
    {
        return Pattern.compile(Arrays.stream(pattern.split("\\*", -1)).map(Pattern::quote).collect(Collectors.joining(".*")));
    }

    /**
     * Compiles a pattern for class names.
     *
     * @param pattern the pattern, with dots or slashes between packages
     * @return the compiled pattern, to be matched against the whole internal name
     */
    public static Pattern forClasses(String pattern)
    {
        return forMembers(pattern.replace('.', '/'));
    }
}
