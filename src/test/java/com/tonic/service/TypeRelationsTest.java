package com.tonic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.model.MemberName;
import com.tonic.service.vm.CompiledProject;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("type relations follow the rules of the language")
class TypeRelationsTest
{

    private static final String SOURCE = "package a; import java.util.*;\n"
            + "interface Shape extends Comparable<Shape> { int area(); String name(); default int twice() { return 2 * area(); } }\n"
            + "class Named { public String name() { return \"n\"; } int hidden() { return 1; } private int own() { return 1; } static int count() { return 0; } }\n"
            + "abstract class Base extends Named implements Shape { public int compareTo(Shape other) { return area() - other.area(); } private int own() { return 2; } static int count() { return 1; } }\n"
            + "class Square extends Base { public int area() { return 4; } int hidden() { return 2; } public int compareTo(Shape other) { return 0; } }\n"
            + "class Worker extends Thread { public void run() { } }\n"
            + "public class Main { }\n";

    private static MemberName method(String owner, String name, String descriptor)
    {
        return new MemberName(owner, name, descriptor);
    }

    @Test
    void followsTypesAndMethodsBothWays(@TempDir Path classes) throws Exception
    {
        try (CompiledProject ignored = new CompiledProject(classes, "Main", SOURCE))
        {
            TypeRelations relations = new TypeRelations(ProjectService.getInstance().getCurrentProject());

            assertEquals(List.of("a/Named", "a/Shape"), relations.getSupertypes("a/Base"));
            assertEquals(List.of("a/Base", "a/Named", "a/Shape", "java/lang/Object", "java/lang/Comparable"), List.copyOf(relations.getAllSupertypes("a/Square")));
            assertEquals(Set.of("a/Shape", "a/Base", "a/Square"), relations.getAllSubtypes("java/lang/Comparable"));

            assertEquals(List.of(method("a/Square", "area", "()I")), relations.getOverriding(method("a/Shape", "area", "()I")));
            assertEquals(List.of(method("a/Named", "name", "()Ljava/lang/String;")), relations.getOverriding(method("a/Shape", "name", "()Ljava/lang/String;")), "a method inherited from a class that does not implement the interface implements it");
            assertEquals(List.of(method("a/Worker", "run", "()V")), relations.getOverriding(method("java/lang/Runnable", "run", "()V")), "through a class of the JDK");
            assertEquals(List.of(method("a/Square", "hidden", "()I")), relations.getOverriding(method("a/Named", "hidden", "()I")));
            assertEquals(List.of(), relations.getOverriding(method("a/Named", "own", "()I")), "private methods are not overridden");
            assertEquals(List.of(), relations.getOverriding(method("a/Named", "count", "()I")), "static methods are not overridden");
        }
    }

    @Test
    void looksThroughTheMethodsAddedForGenericTypes(@TempDir Path classes) throws Exception
    {
        try (CompiledProject ignored = new CompiledProject(classes, "Main", SOURCE))
        {
            TypeRelations relations = new TypeRelations(ProjectService.getInstance().getCurrentProject());
            MemberName inJava = method("java/lang/Comparable", "compareTo", "(Ljava/lang/Object;)I");
            MemberName inBase = method("a/Base", "compareTo", "(La/Shape;)I");
            MemberName inSquare = method("a/Square", "compareTo", "(La/Shape;)I");

            assertEquals(Set.of(inBase, inSquare), Set.copyOf(relations.getOverriding(inJava)));
            assertEquals(List.of(inSquare), relations.getOverriding(inBase));
            assertEquals(List.of(inJava), relations.getOverridden(inBase));
            assertEquals(List.of(inBase), relations.getOverridden(inSquare).subList(0, 1));
        }
    }
}
