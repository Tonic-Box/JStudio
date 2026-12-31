package com.tonic.ui.editor.source;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** Leaves the annotations out of a class's source, in which each has a line of its own. */
final class AnnotationFilter
{

    private static final String DECLARATION = "@interface ";

    private AnnotationFilter()
    {
    }

    /** A source without annotations. */
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    static final class Filtered
    {
        final String text;

        /** The line each line of the source has now, counted from 0, or -1 for one that was left out. */
        final int[] lineMap;
    }

    static Filtered filter(String source)
    {
        String[] lines = source.split("\n", -1);
        int[] lineMap = new int[lines.length];
        List<String> kept = new ArrayList<>();
        for (int i = 0; i < lines.length; i++)
        {
            String line = lines[i].trim();
            if (line.startsWith("@") && !line.startsWith(DECLARATION))
            {
                lineMap[i] = -1;
            }
            else
            {
                lineMap[i] = kept.size();
                kept.add(lines[i]);
            }
        }
        return new Filtered(String.join("\n", kept), lineMap);
    }
}
