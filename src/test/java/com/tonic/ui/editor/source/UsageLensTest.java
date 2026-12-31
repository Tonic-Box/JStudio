package com.tonic.ui.editor.source;

import com.tonic.event.events.FindUsagesEvent;
import com.tonic.model.LineSpan;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UsageLensTest
{

    private static final String[] SOURCE =
            {
                    "package com.example;",
                    "",
                    "public class Foo {",
                    "    private int x;",
                    "",
                    "    public void bar() {",
                    "    }",
                    "}"
            };

    private static UsageLens.LensTarget target(FindUsagesEvent.TargetType type, String name, String desc, int startLine, int count)
    {
        return new UsageLens.LensTarget(type, name, desc, new LineSpan(startLine, startLine), count);
    }

    @Test
    void fieldWithoutBlankAboveUsesEndOfLine()
    {
        List<UsageLens.LensEntry> entries = UsageLens.compute(SOURCE, List.of(target(FindUsagesEvent.TargetType.FIELD, "x", "I", 4, 2)));

        assertEquals(1, entries.size());
        UsageLens.LensEntry e = entries.get(0);
        assertTrue(e.endOfLine);
        assertEquals(3, e.anchorLine);
        assertEquals(3, e.declarationLine);
        assertEquals(FindUsagesEvent.TargetType.FIELD, e.targetType);
        assertEquals("x", e.memberName);
        assertEquals("I", e.memberDescriptor);
        assertEquals("2 usages", e.text);
    }

    @Test
    void classWithBlankAboveUsesAboveLine()
    {
        List<UsageLens.LensEntry> entries = UsageLens.compute(SOURCE, List.of(target(FindUsagesEvent.TargetType.CLASS, "com/example/Foo", null, 3, 5)));

        assertEquals(1, entries.size());
        UsageLens.LensEntry e = entries.get(0);
        assertFalse(e.endOfLine);
        assertEquals(1, e.anchorLine);
        assertEquals(2, e.declarationLine);
        assertEquals(FindUsagesEvent.TargetType.CLASS, e.targetType);
        assertEquals("5 usages", e.text);
    }

    @Test
    void mixedTargetsSortedByAnchorLine()
    {
        List<UsageLens.LensEntry> entries = UsageLens.compute(SOURCE, List.of(target(FindUsagesEvent.TargetType.METHOD, "bar", "()V", 6, 1), target(FindUsagesEvent.TargetType.CLASS, "com/example/Foo", null, 3, 5), target(FindUsagesEvent.TargetType.FIELD, "x", "I", 4, 2)));

        assertEquals(3, entries.size());
        assertEquals(FindUsagesEvent.TargetType.CLASS, entries.get(0).targetType);
        assertEquals(FindUsagesEvent.TargetType.FIELD, entries.get(1).targetType);
        assertEquals(FindUsagesEvent.TargetType.METHOD, entries.get(2).targetType);
    }

    @Test
    void pluralizesAndHandlesZero()
    {
        assertEquals("1 usage", UsageLens.compute(SOURCE, List.of(target(FindUsagesEvent.TargetType.METHOD, "bar", "()V", 6, 1))).get(0).text);
        assertEquals("no usages", UsageLens.compute(SOURCE, List.of(target(FindUsagesEvent.TargetType.METHOD, "bar", "()V", 6, 0))).get(0).text);
    }
}
