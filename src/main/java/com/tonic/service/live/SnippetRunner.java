package com.tonic.service.live;

import com.tonic.live.RemoteCall;
import com.tonic.yabr.parser.ClassFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Compiles Java statements against a project and runs them in the JVM that runs the project. */
public final class SnippetRunner
{

    private final LiveProject live;

    /**
     * Creates a runner.
     *
     * @param live the JVM and its project
     */
    public SnippetRunner(LiveProject live)
    {
        this.live = live;
    }

    /**
     * Starts to run statements.
     *
     * @param code the statements, after imports if there are any; a return statement gives the result
     * @param contextClass the internal name of the project's class whose class loader finds the classes the statements use
     * @return the running code
     * @throws IllegalArgumentException if the statements do not compile, with the compiler's messages
     * @throws IOException if the connection to the JVM fails
     */
    public RemoteCall run(String code, String contextClass) throws IOException
    {
        SnippetCompiler compiler = new SnippetCompiler(new ProjectClasspath(live.getProject()), live.getSession().getInfo().getJavaRelease());
        SnippetCompiler.Result compiled = compiler.compile(code);
        if (!compiled.isSuccess())
        {
            throw new IllegalArgumentException(String.join("\n", compiled.getMessages()));
        }

        List<ClassFile> classes = new ArrayList<>();
        for (byte[] classFile : compiled.getClasses().values())
        {
            classes.add(new ClassFile(new ByteArrayInputStream(classFile)));
        }
        Map<String, byte[]> inJvm = new HashMap<>();
        for (ClassFile classFile : live.getNames().forJvm(classes))
        {
            inJvm.put(classFile.getClassName().replace('/', '.'), classFile.write());
        }
        return live.getSession().eval(inJvm, compiled.getMainBinaryName(), live.getNames().toJvm().classAfter(contextClass));
    }
}
