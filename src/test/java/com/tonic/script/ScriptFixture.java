package com.tonic.script;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.event.events.ScriptConsoleEvent;
import com.tonic.model.ProjectModel;
import com.tonic.script.run.ScriptLanguage;
import com.tonic.script.run.ScriptLaunch;
import com.tonic.script.run.ScriptOutcome;
import com.tonic.script.run.ScriptTarget;
import com.tonic.script.store.Script;
import com.tonic.yabr.parser.ClassPool;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/** Runs scripts on a small project compiled from source and keeps what they write. */
public final class ScriptFixture
{

    private final ProjectModel project = new ProjectModel();
    private final List<String> output = new CopyOnWriteArrayList<>();
    private ScriptLaunch launch;

    /**
     * Compiles a class of the package com.example into the project.
     *
     * @param folder an empty folder
     * @param name the class's simple name
     * @param source its source without the package
     */
    public ScriptFixture(Path folder, String name, String source) throws IOException
    {
        Path file = Files.writeString(folder.resolve(name + ".java"), "package com.example;\n" + source);
        assertEquals(0, ToolProvider.getSystemJavaCompiler().run(null, null, null, "-g", "-nowarn", "-d", folder.toString(), file.toString()));
        project.setClassPool(new ClassPool());
        try (Stream<Path> classes = Files.list(folder.resolve("com/example")))
        {
            for (Path compiled : classes.sorted().collect(Collectors.toList()))
            {
                project.addClass(project.getClassPool().loadClass(Files.readAllBytes(compiled)));
            }
        }
    }

    /**
     * Runs a script for all classes.
     *
     * @param language its language
     * @param source its source
     * @return how it ended
     */
    public ScriptOutcome run(ScriptLanguage language, String source)
    {
        output.clear();
        launch = new ScriptLaunch(new Script("test", language, source), ScriptTarget.everything(), true, this, this::keep);
        return launch.run(project, null);
    }

    public ProjectModel getProject()
    {
        return project;
    }

    public List<String> getOutput()
    {
        return output;
    }

    /** Stops the running script. */
    public void stop()
    {
        launch.stop();
    }

    private void keep(ScriptConsoleEvent event)
    {
        if (event.getKind() == ScriptConsoleEvent.Kind.MESSAGE)
        {
            output.add(event.getText());
        }
    }
}
