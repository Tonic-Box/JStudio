package com.tonic.ui.editor.source;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("hidden annotations leave everything else and the lines it is on")
class AnnotationFilterTest
{

    @Test
    void leavesOutTheAnnotationsOfNestedClassesToo()
    {
        AnnotationFilter.Filtered filtered = AnnotationFilter.filter("@Mark(\"a(\")\nclass A {\n\n\t@interface Kind {\n\t}\n\n\t@Outer.Mark\n\tclass B {\n\t}\n}\n");

        assertEquals("class A {\n\n\t@interface Kind {\n\t}\n\n\tclass B {\n\t}\n}\n", filtered.text);
        assertArrayEquals(new int[]{-1, 0, 1, 2, 3, 4, -1, 5, 6, 7, 8}, filtered.lineMap);
    }
}
