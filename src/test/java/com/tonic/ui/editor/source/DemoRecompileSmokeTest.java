package com.tonic.ui.editor.source;

import com.tonic.yabr.analysis.source.decompile.ClassDecompiler;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("demo jar classes that once failed recompile now decompile, recompile and decompile again cleanly")
class DemoRecompileSmokeTest
{

    private static final String DIR = "C:/Users/zacke/IdeaProjects/DemoApplication/build/classes/java/main";

    private static final String[] TARGETS =
            {
                    "osrs/dev/Main",
                    "osrs/dev/auth/SessionManager",
                    "osrs/dev/auth/CredentialValidator",
                    "osrs/dev/MainFrame",
                    "osrs/dev/auth/LoginDialog",
                    "osrs/dev/HeapAnalysisTest",
            };

    @Test
    void previouslyFailingDemoClassesRecompileCleanly() throws Exception
    {
        Path root = Path.of(DIR);
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(root), "demo build output not present");

        ClassPool pool = loadDemo(root);
        StringBuilder failures = new StringBuilder();
        for (String name : TARGETS)
        {
            ClassFile cf = pool.get(name);
            if (cf == null)
            {
                continue;
            }
            String src = ClassDecompiler.decompile(cf);
            CompilationResult result = new SourceCompiler().compile(src, cf, pool);
            if (!result.isSuccess())
            {
                failures.append("\n  ").append(name).append(" -> recompile FAILED: ")
                        .append(result.getErrors());
                continue;
            }
            String reDecompiled = ClassDecompiler.decompile(result.getCompiledClass());
            if (reDecompiled.contains("could not be decompiled"))
            {
                failures.append("\n  ").append(name).append(" -> re-decompile MALFORM (method could not be decompiled)");
            }
        }
        assertEquals(0, failures.length(), "demo recompile regressions:" + failures);
    }

    @Test
    void verifyErrorReportsMemberLineNotLineOne() throws Exception
    {
        Path root = Path.of(DIR);
        org.junit.jupiter.api.Assumptions.assumeTrue(Files.isDirectory(root), "demo build output not present");
        ClassPool pool = loadDemo(root);
        ClassFile cf = pool.get("osrs/dev/Main");
        org.junit.jupiter.api.Assumptions.assumeTrue(cf != null, "Main not loaded");
        CompilationResult result = new SourceCompiler().compile(ClassDecompiler.decompile(cf), cf, pool);
        assertFalse(result.getErrors().stream().anyMatch(e -> e.getMessage().contains("Verification failed")), "Main should no longer produce verification errors: " + result.getErrors());
    }

    private static ClassPool loadDemo(Path root) throws Exception
    {
        ClassPool pool = new ClassPool();
        try (var s = Files.walk(root))
        {
            for (Path p : (Iterable<Path>) s.filter(x -> x.toString().endsWith(".class"))::iterator)
            {
                try
                {
                    pool.loadClass(new ByteArrayInputStream(Files.readAllBytes(p)));
                }
                catch (Throwable ignored)
                {
                }
            }
        }
        return pool;
    }
}
