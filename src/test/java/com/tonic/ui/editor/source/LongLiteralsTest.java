package com.tonic.ui.editor.source;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LongLiteralsTest
{

    private static final String RUN = IntStream.range(0, 4_000).mapToObj(i -> "\"a\\u0041\\\"" + i + "\"").collect(Collectors.joining(", "));
    private static final String SOURCE = "@Named({" + RUN + "})\nclass A {\n    String s = \"short\";\n    String[] t = {" + RUN + "};\n}\n";

    @Test
    @DisplayName("what is hidden from the editor comes back unchanged, also around edits")
    void hiddenTextComesBack()
    {
        LongLiterals literals = new LongLiterals(SOURCE);
        String shown = literals.getShortened();

        assertTrue(shown.length() < 1_000, shown);
        assertEquals(SOURCE.lines().count(), shown.lines().count());
        assertEquals(SOURCE.replace("short", "other"), literals.expandAll(shown.replace("short", "other")));
    }

    @Test
    @DisplayName("an edited stand-in is refused, as what it hides would be lost")
    void editedStandInIsRefused()
    {
        LongLiterals literals = new LongLiterals(SOURCE);
        String damaged = literals.getShortened().replaceFirst("<[0-9]", "<x");

        assertThrows(IllegalArgumentException.class, () -> literals.expandAll(damaged));
    }
}
