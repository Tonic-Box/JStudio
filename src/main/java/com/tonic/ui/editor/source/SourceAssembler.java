package com.tonic.ui.editor.source;

import com.tonic.model.ClassSource;
import com.tonic.model.LineSpan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Splits a decompiled class source into header and per-method slices by the decompiler's method line spans, and reassembles it from cleaned pieces, keeping the original text wherever a piece is missing. */
public final class SourceAssembler
{

    private SourceAssembler()
    {
    }

    /**
     * Returns the region before the first method: package, imports, class declaration and fields.
     *
     * @param source the class's source
     * @return the header text, or the whole source when no method's lines are known
     */
    public static String headerSource(ClassSource source)
    {
        String[] lines = source.getText().split("\n", -1);
        int firstStart = firstMethodStart(source, lines.length + 1);
        return join(lines, 1, firstStart - 1);
    }

    /**
     * Returns one method's source, from declaration through closing brace.
     *
     * @param source the class's source
     * @param name the method name
     * @param desc the method descriptor
     * @return the method's slice, or null when its lines are not known
     */
    public static String methodSource(ClassSource source, String name, String desc)
    {
        LineSpan span = source.getLines().getMethods().get(name + desc);
        if (span == null)
        {
            return null;
        }
        return join(source.getText().split("\n", -1), span.getStartLine(), span.getEndLine());
    }

    /**
     * Reassembles the class from cleaned pieces, keeping the original lines for any missing piece and for text between members.
     *
     * @param source the class's source
     * @param cleanedShell the replacement header region, or null to keep the original
     * @param cleanedBodiesByKey replacement method slices keyed by name plus descriptor; may be null
     * @return the reassembled source
     */
    public static String assemble(ClassSource source, String cleanedShell, Map<String, String> cleanedBodiesByKey)
    {
        String[] lines = source.getText().split("\n", -1);
        List<Span> ordered = orderedSpans(source);
        int firstStart = ordered.isEmpty() ? lines.length + 1 : ordered.get(0).start;

        List<String> segments = new ArrayList<>();
        segments.add(cleanedShell != null ? cleanedShell : join(lines, 1, firstStart - 1));

        int i = firstStart;
        int spanIdx = 0;
        while (i <= lines.length)
        {
            if (spanIdx < ordered.size() && ordered.get(spanIdx).start == i)
            {
                Span span = ordered.get(spanIdx);
                String body = cleanedBodiesByKey != null ? cleanedBodiesByKey.get(span.key) : null;
                segments.add(body != null ? body : join(lines, span.start, span.end));
                i = span.end + 1;
                spanIdx++;
            }
            else
            {
                segments.add(lines[i - 1]);
                i++;
            }
        }
        return String.join("\n", segments);
    }

    private static List<Span> orderedSpans(ClassSource source)
    {
        List<Span> ordered = new ArrayList<>();
        source.getLines().getMethods().forEach((key, span) -> ordered.add(new Span(key, span.getStartLine(), span.getEndLine())));
        ordered.sort(Comparator.comparingInt(a -> a.start));
        return ordered;
    }

    private static int firstMethodStart(ClassSource source, int fallback)
    {
        return source.getLines().getMethods().values().stream().mapToInt(LineSpan::getStartLine).min().orElse(fallback);
    }

    private static String join(String[] lines, int from, int to)
    {
        int start = Math.max(from, 1);
        int end = Math.min(to, lines.length);
        if (start > end)
        {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = start; i <= end; i++)
        {
            if (i > start)
            {
                sb.append('\n');
            }
            sb.append(lines[i - 1]);
        }
        return sb.toString();
    }

    private static final class Span
    {
        final String key;
        final int start;
        final int end;

        Span(String key, int start, int end)
        {
            this.key = key;
            this.start = start;
            this.end = end;
        }
    }
}
