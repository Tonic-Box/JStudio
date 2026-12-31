package com.tonic.model;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class SourceLineMapsTest
{

    private static NavigableMap<Integer, Integer> map(int... offsetLinePairs)
    {
        NavigableMap<Integer, Integer> m = new TreeMap<>();
        for (int i = 0; i < offsetLinePairs.length; i += 2)
        {
            m.put(offsetLinePairs[i], offsetLinePairs[i + 1]);
        }
        return m;
    }

    @Test
    void sourceLineForPcPrefersCeiling()
    {
        NavigableMap<Integer, Integer> m = map(0, 10, 5, 11, 12, 13);
        assertEquals(11, SourceLineMaps.sourceLineForPc(m, 5));
        assertEquals(11, SourceLineMaps.sourceLineForPc(m, 3));
        assertEquals(10, SourceLineMaps.sourceLineForPc(m, 0));
    }

    @Test
    void sourceLineForPcFallsBackToFloorPastLastOffset()
    {
        NavigableMap<Integer, Integer> m = map(0, 10, 5, 11);
        assertEquals(11, SourceLineMaps.sourceLineForPc(m, 99));
    }

    @Test
    void sourceLineForPcHandlesNullAndEmpty()
    {
        assertEquals(-1, SourceLineMaps.sourceLineForPc(null, 0));
        assertEquals(-1, SourceLineMaps.sourceLineForPc(new TreeMap<>(), 0));
    }

    @Test
    void pcSpanForSourceLineExtendsBackToPreviousAnchor()
    {
        NavigableMap<Integer, Integer> m = map(0, 10, 5, 11, 8, 11, 12, 13);
        assertArrayEquals(new int[]{1, 8}, SourceLineMaps.pcSpanForSourceLine(m, 11));
    }

    @Test
    void pcSpanForSourceLineCoversInstructionsBeforeTheAnchor()
    {
        NavigableMap<Integer, Integer> m = map(0, 10, 2, 10, 8, 11);
        assertArrayEquals(new int[]{3, 8}, SourceLineMaps.pcSpanForSourceLine(m, 11));
    }

    @Test
    void pcSpanForSourceLineStartsAtZeroForFirstLine()
    {
        NavigableMap<Integer, Integer> m = map(3, 10, 9, 11);
        assertArrayEquals(new int[]{0, 3}, SourceLineMaps.pcSpanForSourceLine(m, 10));
    }

    @Test
    void pcSpanForSourceLineReturnsNullForUnmappedLine()
    {
        NavigableMap<Integer, Integer> m = map(0, 10, 5, 11);
        assertNull(SourceLineMaps.pcSpanForSourceLine(m, 42));
        assertNull(SourceLineMaps.pcSpanForSourceLine(null, 11));
    }

    @Test
    void methodKeyForSourceLineFindsContainingSpan()
    {
        Map<String, LineSpan> spans = new LinkedHashMap<>();
        spans.put("a()V", new LineSpan(5, 10));
        spans.put("b()V", new LineSpan(12, 20));

        assertEquals("a()V", SourceLineMaps.methodKeyForSourceLine(spans, 7));
        assertEquals("b()V", SourceLineMaps.methodKeyForSourceLine(spans, 12));
        assertNull(SourceLineMaps.methodKeyForSourceLine(spans, 11));
        assertNull(SourceLineMaps.methodKeyForSourceLine(spans, 99));
        assertNull(SourceLineMaps.methodKeyForSourceLine(null, 7));
    }

    @Test
    void methodKeyForSourceLinePicksInnermostOnOverlap()
    {
        Map<String, LineSpan> spans = new LinkedHashMap<>();
        spans.put("outer()V", new LineSpan(5, 30));
        spans.put("inner()V", new LineSpan(10, 20));
        assertEquals("inner()V", SourceLineMaps.methodKeyForSourceLine(spans, 15));
    }
}
