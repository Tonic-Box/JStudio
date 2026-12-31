package com.tonic.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

/** A line of a class's source told by the method, field or class it is in or beside, so that it can be found when the source is written differently. */
@Getter
@EqualsAndHashCode
@RequiredArgsConstructor
public final class LineAnchor
{

    /** The internal name of the class that declares the member, or of the class itself. */
    private final String owner;

    /** The member's name, or null for the class itself. */
    private final String name;

    /** The member's descriptor, or null for the class itself. */
    private final String descriptor;

    /** Whether the lines are counted from the member's last line rather than its first. */
    private final boolean fromEnd;

    /** How many lines further down the line is, negative for one further up. */
    private final int distance;

    /**
     * Tells a line by what it is in, else by what comes next after it, else by what comes last before it.
     *
     * @param project the project the class belongs to
     * @param className the internal name of the class the source was written for
     * @param lines where the source has what of the class
     * @param line the line, counted from 1
     * @return the anchor, or null for a line before the class, as an import is
     */
    public static LineAnchor of(ProjectModel project, String className, MemberLines lines, int line)
    {
        if (lines.getDeclaration() == null || line < lines.getDeclaration().getStartLine())
        {
            return null;
        }

        Map<LineAnchor, LineSpan> spans = new LinkedHashMap<>();
        collect(project, className, lines, spans);
        Comparator<Map.Entry<LineAnchor, LineSpan>> byStart = Comparator.comparingInt(place -> place.getValue().getStartLine());
        Comparator<Map.Entry<LineAnchor, LineSpan>> byEnd = Comparator.comparingInt(place -> place.getValue().getEndLine());

        return spans.entrySet().stream().filter(place -> place.getValue().contains(line)).max(byStart).map(place -> place.getKey().fromEnd(line - place.getValue().getEndLine()))
                .or(() -> spans.entrySet().stream().filter(place -> place.getValue().getStartLine() > line).min(byStart).map(place -> place.getKey().fromStart(line - place.getValue().getStartLine())))
                .or(() -> spans.entrySet().stream().max(byEnd).map(place -> place.getKey().fromEnd(line - place.getValue().getEndLine())))
                .orElse(null);
    }

    private static void collect(ProjectModel project, String className, MemberLines lines, Map<LineAnchor, LineSpan> spans)
    {
        if (lines.getDeclaration() != null)
        {
            spans.put(new LineAnchor(className, null, null, false, 0), lines.getDeclaration());
        }
        ClassEntryModel entry = project.getClass(className);
        if (entry != null)
        {
            entry.getMethods().forEach(method -> put(className, method.getName(), method.getDescriptor(), lines.getMethods(), spans));
            entry.getFields().forEach(field -> put(className, field.getName(), field.getDescriptor(), lines.getFields(), spans));
        }
        lines.getNested().forEach((name, nested) -> collect(project, name, nested, spans));
    }

    private static void put(String owner, String name, String descriptor, Map<String, LineSpan> lines, Map<LineAnchor, LineSpan> spans)
    {
        LineSpan span = lines.get(name + descriptor);
        if (span != null)
        {
            spans.put(new LineAnchor(owner, name, descriptor, false, 0), span);
        }
    }

    private LineAnchor fromStart(int lines)
    {
        return new LineAnchor(owner, name, descriptor, false, lines);
    }

    private LineAnchor fromEnd(int lines)
    {
        return new LineAnchor(owner, name, descriptor, true, lines);
    }

    /**
     * Finds the line in a source.
     *
     * @param className the internal name of the class the source was written for
     * @param lines where the source has what of the class
     * @return the line, counted from 1, or 0 when the source does not have the member
     */
    public int lineIn(String className, MemberLines lines)
    {
        MemberLines declaring = lines.of(className, owner);
        LineSpan span = declaring == null ? null : spanIn(declaring);
        if (span == null)
        {
            return 0;
        }
        int line = (fromEnd ? span.getEndLine() : span.getStartLine()) + distance;
        return fromEnd && distance <= 0 ? Math.max(line, span.getStartLine()) : Math.max(line, 1);
    }

    private LineSpan spanIn(MemberLines lines)
    {
        if (name == null)
        {
            return lines.getDeclaration();
        }
        return (descriptor.startsWith("(") ? lines.getMethods() : lines.getFields()).get(name + descriptor);
    }

    /**
     * Follows the member through renames.
     *
     * @param renames the renames
     * @return the same line under the later names
     */
    public LineAnchor after(Renames renames)
    {
        if (name == null)
        {
            return new LineAnchor(renames.classAfter(owner), null, null, fromEnd, distance);
        }
        MemberName member = renames.memberAfter(new MemberName(owner, name, descriptor));
        return new LineAnchor(member.getOwner(), member.getName(), member.getDescriptor(), fromEnd, distance);
    }
}
