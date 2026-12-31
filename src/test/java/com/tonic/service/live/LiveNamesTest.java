package com.tonic.service.live;

import static com.tonic.yabr.type.AccessFlags.ACC_PUBLIC;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectRenames;
import com.tonic.service.ProjectService;
import com.tonic.yabr.builder.ClassBuilder;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.MissingClassPolicy;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("a JVM keeps the names it started with while the project is renamed")
class LiveNamesTest
{

    private static ClassFile withFoo(String name, String parent)
    {
        return ClassBuilder.create(name).access(ACC_PUBLIC).superClass(parent).addMethod(ACC_PUBLIC, "foo", "()V").code().aload(0).invokevirtual(name, "foo", "()V").vreturn().end().end().build();
    }

    private static Set<String> methods(ClassFile classFile)
    {
        return classFile.getMethods().stream().map(MethodEntry::getName).filter(name -> !name.startsWith("<")).collect(Collectors.toSet());
    }

    @Test
    @DisplayName("classes are translated both ways, with the methods they override")
    void classesAreTranslated() throws Exception
    {
        ProjectModel project = ProjectService.getInstance().newProject("test");
        project.addClass(withFoo("a/Base", "java/lang/Object"));
        project.addClass(withFoo("a/Sub", "a/Base"));
        LiveNames names = new LiveNames(project);
        ProjectRenames.renameClass(this, project, "a/Base", "a/Parent", MissingClassPolicy.FAIL);
        ProjectRenames.renameMethod(this, project, project.getClass("a/Sub").getMethod("foo", "()V"), "start", MissingClassPolicy.FAIL);

        ClassFile forJvm = names.forJvm(List.of(project.getClass("a/Sub").getClassFile())).get(0);
        assertEquals("a/Base", forJvm.getSuperClassName());
        assertEquals(Set.of("foo"), methods(forJvm));

        ClassFile loadedLater = names.forProject(List.of(withFoo("a/Other", "a/Sub")), wanted -> List.of(withFoo("a/Sub", "a/Base"), withFoo("a/Base", "java/lang/Object"))).get(0);
        assertEquals(Set.of("start"), methods(loadedLater));

        assertEquals("a.Parent[2]@1f", names.valueInProject("a.Base[2]@1f"));
        assertEquals("start", names.methodInProject("a/Sub", "foo"));
    }

    @Test
    @DisplayName("messages about a snippet name the line that was typed")
    void messagesNameTheLine()
    {
        SnippetCompiler compiler = new SnippetCompiler(new ProjectClasspath(new ProjectModel()), 11);

        List<String> messages = compiler.compile("// a comment\nimport java.util.*;\n\nint a = 1;\nString s = a;\nreturn s;").getMessages();

        assertEquals(1, messages.size());
        assertTrue(messages.get(0).contains("line 5"), messages.get(0));
    }
}
