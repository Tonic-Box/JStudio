package com.tonic.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HtmlTest
{

    @Test
    void whatCannotBeSeenIsShownAsAnEscape()
    {
        assertEquals("a\\u202e\\u200eb&lt;\n", Html.escape("a\u202e\u200eb<\n"));
        assertEquals("\ud83d\ude00\\ud83d", Html.escape("\ud83d\ude00\ud83d"));
    }
}
