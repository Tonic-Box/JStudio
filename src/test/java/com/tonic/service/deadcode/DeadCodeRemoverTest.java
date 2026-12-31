package com.tonic.service.deadcode;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.CompiledProject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeadCodeRemoverTest
{
    private static final String SOURCE = String.join("\n",
            "package a;",
            "public class App {",
            "    interface Listener { default String heard() { return \"default\"; } default void never() { } }",
            "    static class Loud implements Listener { public String heard() { return \"loud\"; } }",
            "    static class Parent { int unread; long unreadLong; static double unreadStatic; static String read = \"read\"; static String made() { return \"made\"; } }",
            "    static class Kid extends Parent { Kid() { unread = 1; unreadLong = 2; Kid.unreadStatic = 3; } }",
            "    static class Bridge extends Parent { }",
            "    enum Mood { GOOD, BAD }",
            "    static class Unused { void a() { b(); } void b() { a(); } }",
            "    public static String result;",
            "    public static void main(String[] args) {",
            "        new Kid();",
            "        result = ((Listener) new Loud()).heard() + Bridge.made() + Bridge.read + new java.util.EnumMap<Mood, String>(java.util.Map.of(Mood.BAD, \"x\"));",
            "    }",
            "}");

    @TempDir
    Path folder;

    @Test
    void whatIsLeftRunsAsBefore() throws Exception
    {
        try (CompiledProject compiled = new CompiledProject(folder, "App", SOURCE))
        {
            ProjectModel project = ProjectService.getInstance().getCurrentProject();
            removeDeadCode(project);

            Class<?> app = new Loader(project).loadClass("a.App");
            app.getMethod("main", String[].class).invoke(null, (Object) new String[0]);
            assertEquals("loudmaderead{BAD=x}", app.getField("result").get(null));
        }
    }

    private static void removeDeadCode(ProjectModel project)
    {
        DeadCodeReport report = new DeadCodeAnalyzer(project, new DeadCodeConfig(false, Set.of("a.App#result"), Set.of())).analyze();
        assertEquals(List.of("a/App$Unused"), owners(report.getDeadClasses()));
        assertEquals(Set.of("unread", "unreadLong", "unreadStatic"), report.getDeadFields().stream().map(DeadItem::getName).collect(Collectors.toSet()));
        assertTrue(report.getDeadMethods().stream().anyMatch(method -> method.getName().equals("never")));

        List<DeadItem> dead = new ArrayList<>(report.getDeadClasses());
        dead.addAll(report.getDeadMethods());
        dead.addAll(report.getDeadFields());
        DeadCodeRemover.apply(project, dead);
    }

    private static List<String> owners(List<DeadItem> items)
    {
        return items.stream().map(DeadItem::getOwner).collect(Collectors.toList());
    }

    private static final class Loader extends ClassLoader
    {
        private final Map<String, byte[]> classes = new HashMap<>();

        private Loader(ProjectModel project) throws IOException
        {
            super(null);
            for (ClassEntryModel entry : project.getUserClasses())
            {
                classes.put(entry.getClassName().replace('/', '.'), entry.getClassFile().write());
            }
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException
        {
            byte[] bytes = classes.get(name);
            if (bytes == null)
            {
                throw new ClassNotFoundException(name);
            }
            return defineClass(name, bytes, 0, bytes.length);
        }
    }
}
