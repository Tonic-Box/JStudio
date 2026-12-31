package com.tonic.service.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.CompiledProject;
import com.tonic.yabr.parser.ClassFile;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("sources are exported whole and nowhere else")
class SourceExporterTest
{

    private static final String SOURCE = "package a; class Outer { class Inner { Runnable task = new Runnable() { public void run() { class Local { int found = 4711; } new Local(); } }; } } public class Main { }";

    private static List<String> files(Path folder) throws Exception
    {
        try (Stream<Path> files = Files.walk(folder))
        {
            return files.filter(Files::isRegularFile).map(file -> folder.relativize(file).toString().replace(File.separatorChar, '/')).sorted().collect(Collectors.toList());
        }
    }

    @Test
    void writesEachClassOnceInsideTheTarget(@TempDir Path folder) throws Exception
    {
        try (CompiledProject ignored = new CompiledProject(Files.createDirectory(folder.resolve("classes")), "Main", SOURCE))
        {
            ProjectModel project = ProjectService.getInstance().getCurrentProject();
            project.addClass(new ClassFile("../../escaped", 1));
            Path target = folder.resolve("some/where/out");

            SourceExporter.Outcome outcome = SourceExporter.export(project.getUserClasses(), target.toFile(), ProjectService.ProgressCallback.NONE);

            assertEquals(List.of("a/Main.java", "a/Outer.java"), files(target));
            assertTrue(Files.readString(target.resolve("a/Outer.java")).contains("4711"));
            assertEquals(2, outcome.getWritten());
            assertEquals(Set.of("../../escaped"), outcome.getFailures().keySet());
            assertEquals(Set.of("../../escaped"), ProjectFolderExporter.export(project, folder.resolve("some/where/classes").toFile(), ProjectService.ProgressCallback.NONE).keySet());
            assertEquals(List.of("where"), List.of(folder.resolve("some").toFile().list()));

            File zip = folder.resolve("out.zip").toFile();
            assertEquals(2, SourceExporter.export(project.getUserClasses(), zip, ProjectService.ProgressCallback.NONE).getWritten());
            try (ZipFile written = new ZipFile(zip))
            {
                assertEquals(2, written.size());
                assertEquals(Files.readString(target.resolve("a/Outer.java")), new String(written.getInputStream(written.getEntry("a/Outer.java")).readAllBytes(), StandardCharsets.UTF_8));
            }
        }
    }
}
