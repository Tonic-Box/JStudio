package com.tonic.ui.editor.source;

import com.tonic.model.ClassSource;
import com.tonic.model.MemberLines;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** What a source view shows of a class's source: without annotations if those are hidden, and with overlong strings shortened. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
final class ShownSource
{

    private final String text;

    /** Where the shown text has what of the class. */
    private final MemberLines lines;

    private final LongLiterals literals;
    private final boolean withoutAnnotations;

    static ShownSource of(ClassSource source, boolean withoutAnnotations)
    {
        String text = source.getText();
        MemberLines lines = source.getLines();
        if (withoutAnnotations)
        {
            AnnotationFilter.Filtered filtered = AnnotationFilter.filter(text);
            text = filtered.text;
            lines = lines.moved(line -> filtered.lineMap[line - 1] + 1);
        }
        LongLiterals literals = new LongLiterals(text);
        return new ShownSource(literals.getShortened(), lines, literals, withoutAnnotations);
    }

    ShownSource edited(String newText, MemberLines newLines)
    {
        return new ShownSource(newText, newLines, literals, withoutAnnotations);
    }
}
