package com.tonic.ui.editor.hex;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HexSearchTest
{

    private static final byte[] BYTES = "abc CAFE Hello hello".getBytes(StandardCharsets.UTF_8);

    @Test
    @DisplayName("finds numbers first, then text in any case, and starts over at the end")
    void findsNumbersAndText()
    {
        assertEquals(1, new HexSearch("62 63").findIn(BYTES, 0).getStart());
        assertEquals(4, new HexSearch("cafe").findIn(BYTES, 0).getStart());
        assertEquals(15, new HexSearch("HELLO").findIn(BYTES, 10).getStart());
        assertEquals(9, new HexSearch("HELLO").findIn(BYTES, 16).getStart());
        assertTrue(new HexSearch("nowhere").findIn(BYTES, 0).isEmpty());
    }
}
