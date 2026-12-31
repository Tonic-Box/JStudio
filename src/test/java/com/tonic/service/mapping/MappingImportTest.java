package com.tonic.service.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.CompiledProject;
import com.tonic.yabr.parser.MissingClassPolicy;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("importing mappings gives every name that can be given")
class MappingImportTest
{

    private static final String SOURCE = "package a; class B implements Runnable { int x; int y; public void run() { c(); } void c() { } } class D extends B { void c() { } } public class Main { }";

    @Test
    void leavesOutOnlyWhatDoesNotFit(@TempDir Path classes) throws Exception
    {
        try (CompiledProject ignored = new CompiledProject(classes, "Main", SOURCE))
        {
            ProjectModel project = ProjectService.getInstance().getCurrentProject();
            Renames wanted = new Renames(Map.of("a/B", "game/Base", "a/Gone", "game/Gone"), Map.of(new MemberName("a/D", "c", "()V"), "update", new MemberName("a/B", "run", "()V"), "execute", new MemberName("a/B", "x", ""), "width", new MemberName("a/B", "y", "J"), "height"));

            MappingImport.Outcome outcome = MappingImport.apply(this, project, wanted, MissingClassPolicy.FAIL);

            Map<MemberName, String> members = Map.of(new MemberName("a/B", "c", "()V"), "update", new MemberName("a/D", "c", "()V"), "update", new MemberName("a/B", "x", "I"), "width");
            assertEquals(members, outcome.getRenames().getRenames().getMembers());
            assertEquals(members, project.getRenames().getMembers());
            assertEquals(Map.of("a/B", "game/Base"), project.getRenames().getClasses());
            assertEquals(2, outcome.getAbsent());
            assertEquals(1, outcome.getRenames().getLeftOut());
            assertTrue(outcome.getRenames().getReasons().get(0).contains("java/lang/Runnable.run"));
            assertNotNull(project.getClass("game/Base").getMethod("update", "()V"));
        }
    }
}
