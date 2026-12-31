package com.tonic.service.vm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/** Compiles Java source of the package a and opens the classes as the current project. */
public final class CompiledProject implements AutoCloseable
{

    private final Path classes;
    private final ClassPool pool = new ClassPool();

    /**
     * Compiles a class and opens it.
     *
     * @param classes the empty folder to put the classes into
     * @param name the class's simple name
     * @param source its source
     */
    public CompiledProject(Path classes, String name, String source) throws IOException
    {
        this.classes = classes;
        compile(name, source);
        ProjectModel project = ProjectService.getInstance().createProject("compiled");
        project.setClassPool(pool);
        try (Stream<Path> files = Files.list(classes.resolve("a")))
        {
            for (Path file : files.filter(path -> path.toString().endsWith(".class")).collect(Collectors.toList()))
            {
                project.addClass(pool.loadClass(Files.readAllBytes(file)));
            }
        }
        VMExecutionService.getInstance().reset();
    }

    /**
     * Compiles another class against the project's.
     *
     * @param name the class's simple name
     * @param source its source
     */
    public void compile(String name, String source) throws IOException
    {
        Path file = Files.createDirectories(classes.resolve("a")).resolve(name + ".java");
        Files.writeString(file, source, StandardCharsets.UTF_8);
        ByteArrayOutputStream errors = new ByteArrayOutputStream();
        int status = ToolProvider.getSystemJavaCompiler().run(null, null, errors, "-nowarn", "-encoding", "UTF-8", "-cp", classes + System.getProperty("path.separator") + System.getProperty("java.class.path"), "-d", classes.toString(), file.toString());
        assertEquals(0, status, errors.toString(StandardCharsets.UTF_8) + "\n" + source);
    }

    /**
     * Finds a method by name.
     *
     * @param className the internal name of the class
     * @param name the method's name
     * @return the first method of that name
     */
    public MethodEntry method(String className, String name)
    {
        List<MethodEntry> methods = pool.get(className).getMethods();
        return methods.stream().filter(method -> method.getName().equals(name)).findFirst().orElseThrow();
    }

    public ClassPool getPool()
    {
        return pool;
    }

    @Override
    public void close()
    {
        VMExecutionService.getInstance().shutdown();
        ProjectService.getInstance().closeProject();
    }
}
