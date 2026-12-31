package com.tonic.ui.editor.source;

import com.tonic.event.events.FindUsagesEvent;
import com.tonic.model.LineSpan;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Placement of the editor's usage-count lenses: on the blank line above each member declaration, or at the end of the declaration line when there is none. */
public final class UsageLens
{

    /** A member to lens: its kind, identity, declaration span, and usage count. */
    public static final class LensTarget
    {
        final FindUsagesEvent.TargetType type;
        final String memberName;
        final String memberDescriptor;
        final LineSpan span;
        final int count;

        /**
         * Creates a target.
         *
         * @param type the member kind
         * @param memberName the member name
         * @param memberDescriptor the member descriptor
         * @param span where the source has the member
         * @param count the number of usages
         */
        public LensTarget(FindUsagesEvent.TargetType type, String memberName, String memberDescriptor, LineSpan span, int count)
        {
            this.type = type;
            this.memberName = memberName;
            this.memberDescriptor = memberDescriptor;
            this.span = span;
            this.count = count;
        }
    }

    /** One lens to render: where it anchors, what it says, and which member it opens usages for. */
    public static final class LensEntry
    {
        /** 0-based line the text is painted on (blank line above, or the declaration itself). */
        public final int anchorLine;
        /** 0-based declaration line; supplies the indent for above-line placement. */
        public final int declarationLine;
        /** True when there was no blank line and the text is appended after the declaration text. */
        public final boolean endOfLine;
        public final String text;
        public final FindUsagesEvent.TargetType targetType;
        public final String memberName;
        public final String memberDescriptor;
        /** Last painted bounds, used for hit-testing; null until painted. */
        public Rectangle hitBox;

        LensEntry(int anchorLine, int declarationLine, boolean endOfLine, String text, FindUsagesEvent.TargetType targetType, String memberName, String memberDescriptor)
        {
            this.anchorLine = anchorLine;
            this.declarationLine = declarationLine;
            this.endOfLine = endOfLine;
            this.text = text;
            this.targetType = targetType;
            this.memberName = memberName;
            this.memberDescriptor = memberDescriptor;
        }
    }

    private UsageLens()
    {
    }

    /**
     * Builds a lens entry for every target.
     *
     * @param sourceLines the displayed source, split into lines
     * @param targets the members to lens
     * @return the entries sorted by anchor line
     */
    public static List<LensEntry> compute(String[] sourceLines, List<LensTarget> targets)
    {
        List<LensEntry> entries = new ArrayList<>();
        for (LensTarget target : targets)
        {
            int declaration = target.span.getStartLine() - 1;
            int above = declaration - 1;
            boolean blankAbove = above >= 0 && sourceLines[above].isBlank();
            entries.add(new LensEntry(blankAbove ? above : declaration, declaration, !blankAbove, lensText(target.count), target.type, target.memberName, target.memberDescriptor));
        }
        entries.sort(Comparator.comparingInt(e -> e.anchorLine));
        return entries;
    }

    private static String lensText(int count)
    {
        if (count == 0)
        {
            return "no usages";
        }
        return count == 1 ? "1 usage" : count + " usages";
    }
}
