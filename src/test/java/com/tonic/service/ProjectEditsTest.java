package com.tonic.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectChangedEvent;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.yabr.analysis.ClassFactory;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.util.AccessBuilder;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("project edits can be undone, are announced and are there again when the file is next opened")
class ProjectEditsTest
{

    @TempDir
    Path dir;

    private final List<ProjectChange> announced = new ArrayList<>();
    private final EventBus.EventHandler<ProjectChangedEvent> listener = event -> announced.add(event.getChange());
    private File jar;
    private ProjectModel project;

    @BeforeEach
    void openJar() throws Exception
    {
        jar = dir.resolve("app.jar").toFile();
        writeJar("a/One", "a/Two");
        EventBus.getInstance().register(ProjectChangedEvent.class, listener);
        open();
    }

    @AfterEach
    void closeJar()
    {
        EventBus.getInstance().unregister(ProjectChangedEvent.class, listener);
        ProjectService.getInstance().closeProject();
        ProjectDatabaseService.getInstance().close();
        LocalHistoryService.getInstance().detach();
    }

    private void writeJar(String... classes) throws IOException
    {
        ClassPool pool = ClassPool.builder().withoutPlatform().build();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar.toPath())))
        {
            for (String name : classes)
            {
                out.putNextEntry(new ZipEntry(name + ".class"));
                out.write(ClassFactory.createClass(pool, name, new AccessBuilder().setPublic().build()).write());
            }
        }
    }

    private OpenedProject open() throws IOException
    {
        OpenedProject opened = OpenedProject.read(jar, null, ProjectService.ProgressCallback.NONE);
        opened.makeCurrent();
        project = opened.getProject();
        return opened;
    }

    private boolean delete(String className)
    {
        return ProjectEdits.apply(this, project, "Delete " + className, Snapshot.Trigger.DELETE, edited -> edited.removeClass(className));
    }

    private static LocalHistory history()
    {
        return LocalHistoryService.getInstance().getCurrent();
    }

    private static List<String> labels()
    {
        return history().list().stream().map(Snapshot::getLabel).collect(Collectors.toList());
    }

    private void awaitAnnouncements() throws Exception
    {
        SwingUtilities.invokeAndWait(() ->
        {
        });
    }

    @Test
    @DisplayName("an edit is announced, leaves the project unsaved and can be taken back from the history")
    void editIsRecorded() throws Exception
    {
        delete("a/Two");
        awaitAnnouncements();

        assertTrue(project.isDirty());
        assertEquals(List.of("Delete a/Two"), labels());
        assertEquals(Set.of("a/Two"), announced.get(0).getRemovedClasses());

        history().restore(history().list().get(0));
        assertNotNull(project.getClass("a/Two"));
    }

    @Test
    @DisplayName("an edit that changes nothing leaves no trace")
    void emptyEditLeavesNoTrace() throws Exception
    {
        delete("a/Missing");
        awaitAnnouncements();

        assertFalse(project.isDirty());
        assertEquals(List.of(), labels());
        assertEquals(List.of(), announced);
    }

    @Test
    @DisplayName("what an edit changed before it failed is announced and can be taken back")
    void failedEditIsRecorded() throws Exception
    {
        assertThrows(IOException.class, () -> ProjectEdits.apply(this, project, "Half", Snapshot.Trigger.TRANSFORM, edited ->
        {
            edited.removeClass("a/Two");
            throw new IOException("stopped");
        }));
        awaitAnnouncements();

        assertEquals(1, announced.size());
        assertEquals(List.of("Half"), labels());
    }

    @Test
    @DisplayName("saved edits are applied when the file is opened again")
    void savedEditsComeBack() throws Exception
    {
        delete("a/Two");
        ProjectSaver.saveEdits(project);

        assertFalse(project.isDirty());
        assertNull(open().getUndecidedEdits());
        assertNull(project.getClass("a/Two"));
        assertNotNull(project.getClass("a/One"));
    }

    @Test
    @DisplayName("edits of a file that changed since are only applied on request")
    void changedFileKeepsItsClasses() throws Exception
    {
        delete("a/Two");
        ProjectSaver.saveEdits(project);
        writeJar("a/One", "a/Two", "a/Three");

        OpenedProject opened = open();
        assertNotNull(opened.getUndecidedEdits());
        assertEquals(3, project.getClassCount());

        opened.applySavedEdits();
        assertEquals(Set.of("a/One"), Set.copyOf(project.getUserClassNames()));
    }

    @Test
    @DisplayName("a project read before its edits were saved again is known to be outdated")
    void laterSaveOutdatesWhatWasRead() throws Exception
    {
        OpenedProject read = OpenedProject.read(jar, null, ProjectService.ProgressCallback.NONE);
        assertFalse(read.getHistory().isOutdated());

        delete("a/Two");
        ProjectSaver.saveEdits(project);
        assertTrue(read.getHistory().isOutdated());
    }

    @Test
    @DisplayName("a file opens as it is when the edits saved for it cannot be read back")
    void lostEditsDoNotBlockTheFile() throws Exception
    {
        delete("a/Two");
        ProjectSaver.saveEdits(project);
        dropBlobs(dir.resolve("app.jstudio.history"));

        OpenedProject opened = open();
        assertNotNull(opened.getProblem());
        assertEquals(2, project.getClassCount());
    }

    private static void dropBlobs(Path store) throws IOException
    {
        try (FileSystem zip = FileSystems.newFileSystem(store, (ClassLoader) null); Stream<Path> blobs = Files.list(zip.getPath("blobs")))
        {
            for (Path blob : blobs.collect(Collectors.toList()))
            {
                Files.delete(blob);
            }
        }
    }

    @Test
    @DisplayName("a checkpoint outlives the edits that push older snapshots out")
    void checkpointsAreKept() throws IOException
    {
        history().snapshot("Mine", Snapshot.Trigger.MANUAL);
        for (int i = 0; i < 40; i++)
        {
            String name = "b/Added" + i;
            ProjectEdits.apply(this, project, name, Snapshot.Trigger.ADD, edited -> edited.addClass(ClassFactory.createClass(edited.getClassPool(), name, new AccessBuilder().setPublic().build())));
        }

        assertTrue(labels().contains("Mine"));
        assertTrue(labels().size() < 40);
    }
}
