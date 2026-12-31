package com.tonic.model;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class MemberLinesTest
{

    @Test
    @DisplayName("members are found in a text that lacks some of the lines")
    void followsIntoTextWithoutSomeLines()
    {
        int[] newLines = {0, 1, 0, 2, 3, 0, 0};
        MemberLines lines = new MemberLines(Map.of("run()V", new TreeMap<>(Map.of(0, 2, 4, 4))), Map.of("run()V", new LineSpan(2, 4), "gone()V", new LineSpan(5, 6)), Map.of(), new LineSpan(1, 6), Map.of());

        MemberLines moved = lines.moved(line -> newLines[line]);

        assertEquals(2, moved.getMethods().get("run()V").getStartLine());
        assertEquals(3, moved.getMethods().get("run()V").getEndLine());
        assertFalse(moved.getMethods().containsKey("gone()V"));
        assertEquals(3, moved.getDeclaration().getEndLine());
        assertEquals(Map.of(4, 3), moved.getCode().get("run()V"));
    }
}
