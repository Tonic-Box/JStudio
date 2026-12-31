package com.tonic.service;

import static com.tonic.yabr.type.AccessFlags.ACC_PUBLIC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tonic.model.Breakpoint;
import com.tonic.model.CodePlace;
import com.tonic.model.Comment;
import com.tonic.model.LineAnchor;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.debug.BreakpointService;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.yabr.builder.ClassBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MissingClassPolicy;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("a rename takes everything along that belongs to the name")
class ProjectRenamesTest
{

    @TempDir
    Path dir;

    private ProjectModel project;

    @BeforeEach
    void openJar() throws IOException
    {
        ClassFile base = ClassBuilder.create("a/Base").access(ACC_PUBLIC).addMethod(ACC_PUBLIC, "foo", "()V").code().vreturn().end().end().addMethod(ACC_PUBLIC, "foo", "(I)V").code().vreturn().end().end().build();
        ClassFile sub = ClassBuilder.create("a/Sub").access(ACC_PUBLIC).superClass("a/Base").addMethod(ACC_PUBLIC, "foo", "()V").code().vreturn().end().end().build();
        ClassFile child = ClassBuilder.create("a/Child").access(ACC_PUBLIC).superClass("lib/Parent").addMethod(ACC_PUBLIC, "bar", "()V").code().vreturn().end().end().build();
        open(jar("app.jar", base, sub, child));
    }

    @AfterEach
    void closeJar()
    {
        ProjectService.getInstance().closeProject();
        ProjectDatabaseService.getInstance().close();
        LocalHistoryService.getInstance().detach();
    }

    private File jar(String name, ClassFile... classes) throws IOException
    {
        File jar = dir.resolve(name).toFile();
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(jar.toPath())))
        {
            for (ClassFile classFile : classes)
            {
                out.putNextEntry(new ZipEntry(classFile.getClassName() + ".class"));
                out.write(classFile.write());
            }
        }
        return jar;
    }

    private void open(File jar) throws IOException
    {
        OpenedProject opened = OpenedProject.read(jar, null, ProjectService.ProgressCallback.NONE);
        opened.makeCurrent();
        project = opened.getProject();
    }

    private MethodEntryModel method(String className, String name, String descriptor)
    {
        return project.getClass(className).getMethods().stream().filter(method -> method.getName().equals(name) && method.getDescriptor().equals(descriptor)).findFirst().orElse(null);
    }

    private Set<String> methods(String className)
    {
        return project.getClass(className).getMethods().stream().map(method -> method.getName() + method.getDescriptor()).filter(name -> !name.startsWith("<init>")).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("a method is renamed together with those it overrides, but not its overloads")
    void hierarchyIsRenamed()
    {
        int renamed = ProjectRenames.renameMethod(this, project, method("a/Sub", "foo", "()V"), "start", MissingClassPolicy.ASSUME_OBJECT_SUBCLASS);

        assertEquals(2, renamed);
        assertEquals(Set.of("start()V", "foo(I)V"), methods("a/Base"));
        assertEquals(Set.of("start()V"), methods("a/Sub"));
    }

    @Test
    @DisplayName("a missing class that may concern a rename is named, and found once its library is added")
    void missingClassIsFoundInLibrary() throws IOException
    {
        MissingClassesException refused = assertThrows(MissingClassesException.class, () -> ProjectRenames.renameMethod(this, project, method("a/Child", "bar", "()V"), "start", MissingClassPolicy.FAIL));
        assertEquals(Set.of("lib/Parent"), Set.copyOf(refused.getClassNames()));
        assertEquals(Set.of("bar()V"), methods("a/Child"));

        File library = jar("library.jar", ClassBuilder.create("lib/Parent").access(ACC_PUBLIC).build());
        ProjectEdits.setLibraries(this, project, List.of(library));
        assertEquals(1, ProjectRenames.renameMethod(this, project, method("a/Child", "bar", "()V"), "start", MissingClassPolicy.FAIL));

        assertEquals(Set.of("start()V"), methods("a/Child"));
        assertNull(project.getClass("lib/Parent"));
        assertEquals(3, project.getUserClasses().size());

        ProjectDatabaseService.getInstance().setLibraries(List.of(library));
        ProjectDatabaseService.getInstance().save();
        open(project.getSourceFile());
        assertEquals(List.of(library), project.getLibraries());
    }

    @Test
    @DisplayName("a comment and a breakpoint stay on their method through renames, a restart and going back in the history")
    void notesFollow() throws IOException
    {
        Comment comment = new Comment("a/Base", 5, "note");
        comment.setAnchor(new LineAnchor("a/Base", "foo", "()V", false, 1));
        ProjectDatabaseService.getInstance().addComment(comment);
        BreakpointService.getInstance().toggle(new CodePlace(new MemberName("a/Base", "foo", "()V"), 0));
        BreakpointService.getInstance().setEnabled(new CodePlace(new MemberName("a/Base", "foo", "()V"), 0), false);

        rename(() -> ProjectRenames.renameMethod(this, project, method("a/Base", "foo", "()V"), "start", MissingClassPolicy.ASSUME_OBJECT_SUBCLASS));
        rename(() -> ProjectRenames.renameClass(this, project, "a/Base", "b/Named", MissingClassPolicy.ASSUME_OBJECT_SUBCLASS));
        assertNotNull(project.getClass("b/Named"));
        assertEquals("b/Named#start:5", comment.getLocationKey());

        ProjectDatabaseService.getInstance().save();
        ProjectSaver.saveEdits(project);
        open(project.getSourceFile());
        assertEquals(new MemberName("b/Named", "start", "()V"), project.getRenames().memberAfter(new MemberName("a/Base", "foo", "()V")));
        assertEquals("b/Named#start:5", onlyComment().getLocationKey());
        assertEquals(List.of(new Breakpoint(new CodePlace(new MemberName("b/Named", "start", "()V"), 0), false)), BreakpointService.getInstance().getAll());

        LocalHistory history = LocalHistoryService.getInstance().getCurrent();
        rename(() -> history.restore(history.list().get(history.list().size() - 1)));
        assertNotNull(project.getClass("a/Base"));
        assertEquals("a/Base#foo:5", onlyComment().getLocationKey());
        assertEquals(new MemberName("a/Base", "foo", "()V"), BreakpointService.getInstance().getAll().get(0).getPlace().getMethod());
    }

    private void rename(Change change) throws IOException
    {
        Renames before = project.getRenames();
        change.make();
        ProjectDatabaseService.getInstance().follow(project, before.reversed().then(project.getRenames()));
    }

    private static Comment onlyComment()
    {
        List<Comment> comments = ProjectDatabaseService.getInstance().getDatabase().getComments().getAllComments();
        assertEquals(1, comments.size());
        return comments.get(0);
    }

    @FunctionalInterface
    private interface Change
    {
        void make() throws IOException;
    }
}
