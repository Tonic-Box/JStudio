package com.tonic.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("renames made one after another add up to what the names were at first")
class RenamesTest
{

    private static final MemberName ORIGINAL = new MemberName("a/A", "run", "(La/A;)V");
    private static final MemberName LATER = new MemberName("b/B", "start", "(Lb/B;)V");

    private static Renames ofClass(String from, String to)
    {
        return new Renames(Map.of(from, to), Map.of());
    }

    private static Renames ofMember(MemberName member, String to)
    {
        return new Renames(Map.of(), Map.of(member, to));
    }

    @Test
    @DisplayName("a member renamed before or after its class ends up under both new names")
    void orderDoesNotMatter()
    {
        Renames classFirst = ofClass("a/A", "b/B").then(ofMember(new MemberName("b/B", "run", "(Lb/B;)V"), "start"));
        Renames memberFirst = ofMember(ORIGINAL, "start").then(ofClass("a/A", "b/B"));

        assertEquals(LATER, classFirst.memberAfter(ORIGINAL));
        assertEquals(LATER, memberFirst.memberAfter(ORIGINAL));
        assertEquals(ORIGINAL, memberFirst.reversed().memberAfter(LATER));
    }

    @Test
    @DisplayName("names that are given back leave nothing renamed, and swapped ones stay apart")
    void backAndSwapped()
    {
        assertTrue(ofClass("a/A", "b/B").then(ofClass("b/B", "a/A")).isEmpty());
        assertTrue(ofMember(ORIGINAL, "start").then(ofMember(new MemberName("a/A", "start", "(La/A;)V"), "run")).isEmpty());

        Renames swapped = ofClass("a/A", "a/Free").then(ofClass("a/B", "a/A")).then(ofClass("a/Free", "a/B"));
        assertEquals("a/B", swapped.classAfter("a/A"));
        assertEquals("a/A", swapped.classAfter("a/B"));
        assertEquals(2, swapped.getClasses().size());
    }
}
