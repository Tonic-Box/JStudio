package com.tonic.model;

import com.tonic.yabr.analysis.source.decompile.DecompileResult;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;

/** Where a source text has the members and the bytecode of a class, and of the classes declared directly inside it. Lines are counted from 1. */
@Getter
@AllArgsConstructor
public final class MemberLines
{

    /** The lines of a text about which nothing is known. */
    public static final MemberLines UNKNOWN = new MemberLines(Map.of(), Map.of(), Map.of(), null, Map.of());

    /** The line of each bytecode offset that has one, by the method's name and descriptor. */
    private final Map<String, NavigableMap<Integer, Integer>> code;

    /** The lines of each method, from its declaration to its closing brace, by name and descriptor. */
    private final Map<String, LineSpan> methods;

    /** The lines of each field, by name and descriptor. */
    private final Map<String, LineSpan> fields;

    /** The lines of the class's own declaration up to its opening brace, or null when they are not known. */
    private final LineSpan declaration;

    /** The lines of the classes declared directly inside this one, by internal name. */
    private final Map<String, MemberLines> nested;

    static MemberLines of(DecompileResult result)
    {
        return new MemberLines(result.getLineMaps(), converted(result.getMethodSpans(), MemberLines::spanOf), converted(result.getFieldSpans(), MemberLines::spanOf), spanOf(result.getClassSpan()), converted(result.getNested(), MemberLines::of));
    }

    private static LineSpan spanOf(DecompileResult.MemberSpan span)
    {
        return span == null ? null : new LineSpan(span.getStartLine(), span.getEndLine());
    }

    private static <A, B> Map<String, B> converted(Map<String, A> values, Function<A, B> conversion)
    {
        Map<String, B> converted = new LinkedHashMap<>();
        values.forEach((key, value) ->
        {
            B result = conversion.apply(value);
            if (result != null)
            {
                converted.put(key, result);
            }
        });
        return Collections.unmodifiableMap(converted);
    }

    /**
     * Follows the text into another one that has the same lines in other places, or lacks some of them.
     *
     * @param newLine gives the new line for each line, or 0 for one the other text lacks
     * @return the lines in the other text
     */
    public MemberLines moved(IntUnaryOperator newLine)
    {
        return new MemberLines(converted(code, lines -> moved(lines, newLine)), converted(methods, span -> moved(span, newLine)), converted(fields, span -> moved(span, newLine)), moved(declaration, newLine), converted(nested, lines -> lines.moved(newLine)));
    }

    private static NavigableMap<Integer, Integer> moved(NavigableMap<Integer, Integer> lines, IntUnaryOperator newLine)
    {
        NavigableMap<Integer, Integer> moved = new TreeMap<>();
        lines.forEach((offset, line) ->
        {
            int now = newLine.applyAsInt(line);
            if (now > 0)
            {
                moved.put(offset, now);
            }
        });
        return moved;
    }

    private static LineSpan moved(LineSpan span, IntUnaryOperator newLine)
    {
        if (span == null)
        {
            return null;
        }
        int start = 0;
        for (int line = span.getStartLine(); line <= span.getEndLine() && start == 0; line++)
        {
            start = newLine.applyAsInt(line);
        }
        int end = 0;
        for (int line = span.getEndLine(); line >= span.getStartLine() && end == 0; line--)
        {
            end = newLine.applyAsInt(line);
        }
        return start == 0 ? null : new LineSpan(start, end);
    }

    /**
     * Forgets which bytecode the lines were written from.
     *
     * @return the lines of the members alone
     */
    public MemberLines withoutCode()
    {
        return new MemberLines(Map.of(), methods, fields, declaration, converted(nested, MemberLines::withoutCode));
    }

    /**
     * Finds the lines of this class or of one declared inside it, at any depth.
     *
     * @param className the internal name of this class
     * @param wanted the internal name of the class to find
     * @return its lines, or null when the text does not have it
     */
    public MemberLines of(String className, String wanted)
    {
        if (className.equals(wanted))
        {
            return this;
        }
        for (Map.Entry<String, MemberLines> inside : nested.entrySet())
        {
            MemberLines found = inside.getValue().of(inside.getKey(), wanted);
            if (found != null)
            {
                return found;
            }
        }
        return null;
    }

    /**
     * Names the classes declared inside this one, at any depth.
     *
     * @return their internal names
     */
    public Set<String> getNestedClassNames()
    {
        Set<String> names = new HashSet<>(nested.keySet());
        nested.values().forEach(lines -> names.addAll(lines.getNestedClassNames()));
        return names;
    }
}
