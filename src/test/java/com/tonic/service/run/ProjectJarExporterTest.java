package com.tonic.service.run;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.ProjectService;
import com.tonic.yabr.analysis.ClassFactory;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.renamer.Renamer;
import com.tonic.yabr.util.AccessBuilder;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("an exported jar has everything the original has, each thing in its place")
class ProjectJarExporterTest
{

    @TempDir
    Path dir;

    private static byte[] classNamed(String name) throws IOException
    {
        return ClassFactory.createClass(ClassPool.builder().withoutPlatform().build(), name, new AccessBuilder().setPublic().build()).write();
    }

    private static void put(ZipOutputStream out, String path, byte[] data) throws IOException
    {
        out.putNextEntry(new ZipEntry(path));
        out.write(data);
    }

    private File original() throws IOException
    {
        File jar = dir.resolve("app.jar").toFile();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar.toPath())))
        {
            put(out, "META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            put(out, "META-INF/KEY.SF", new byte[]{1});
            put(out, "META-INF/KEY.RSA", new byte[]{2});
            put(out, "launch/Main.class", classNamed("launch/Main"));
            put(out, "BOOT-INF/classes/a/One.class", classNamed("a/One"));
            put(out, "META-INF/versions/9/a/One.class", classNamed("a/One"));
            put(out, "broken/Not.class", new byte[]{1, 2, 3});
            put(out, "BOOT-INF/lib/lib.jar", new byte[]{4, 5, 6});
        }
        return jar;
    }

    @Test
    @DisplayName("classes stay in their folder through a rename, a new one joins its package, and what cannot be read is kept")
    void everythingIsKept() throws IOException
    {
        ProjectModel project = ProjectService.getInstance().read(original(), ProjectService.ProgressCallback.NONE);
        assertEquals(2, project.getUserClasses().size());

        new Renamer(project.getClassPool()).mapClass("a/One", "a/Named").apply();
        project.renamed(new Renames(Map.of("a/One", "a/Named"), Map.of()));
        project.addClass(ClassFactory.createClass(project.getClassPool(), "a/Added", new AccessBuilder().setPublic().build()));
        File exported = dir.resolve("out.jar").toFile();
        ProjectJarExporter.export(project, exported);

        try (ZipFile jar = new ZipFile(exported))
        {
            List<String> files = Collections.list(jar.entries()).stream().filter(entry -> !entry.isDirectory()).map(ZipEntry::getName).sorted().collect(Collectors.toList());
            assertEquals(List.of("BOOT-INF/classes/a/Added.class", "BOOT-INF/classes/a/Named.class", "BOOT-INF/lib/lib.jar", "META-INF/MANIFEST.MF", "META-INF/versions/9/a/One.class", "broken/Not.class", "launch/Main.class"), files);
            assertArrayEquals(new byte[]{1, 2, 3}, jar.getInputStream(jar.getEntry("broken/Not.class")).readAllBytes());
            assertEquals(ZipEntry.STORED, jar.getEntry("BOOT-INF/lib/lib.jar").getMethod());
            assertTrue(jar.getEntry("BOOT-INF/classes/a/").isDirectory());
        }
        assertTrue(ProjectJarExporter.leavesOutSignature(project));
    }
}
