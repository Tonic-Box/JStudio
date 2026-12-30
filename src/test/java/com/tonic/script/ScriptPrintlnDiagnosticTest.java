package com.tonic.script;

import com.tonic.yabr.analysis.ClassFactory;

import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.editor.ASTEditor;
import com.tonic.yabr.analysis.source.editor.Replacement;
import com.tonic.yabr.analysis.source.recovery.MethodRecoverer;
import com.tonic.yabr.analysis.source.recovery.RecoveryLifter;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.script.engine.Script;
import com.tonic.script.engine.ScriptRunner;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Runs the Remove Debug Prints script end to end: prints are removed and every other call stays. */
public class ScriptPrintlnDiagnosticTest
{

    private static final String SCRIPT =
            "ast.onMethodCall((call) => {\n" +
                    "    if (call.owner == \"java/io/PrintStream\"\n" +
                    "        && (call.name == \"println\" || call.name == \"print\")) {\n" +
                    "        return ast.remove();\n" +
                    "    }\n" +
                    "});";

    private static ClassPool loadPool() throws Exception
    {
        ClassPool pool = new ClassPool();
        try (JarFile jar = new JarFile(new File("DemoJar.jar")))
        {
            pool.loadJar(jar);
        }
        return pool;
    }

    /** The pure IR lift->lower round-trip is faithful, so the restore path is sound. */
    @Test
    public void irRoundTripIsFaithful() throws Exception
    {
        ClassFile cf = loadPool().get("osrs/dev/Main");
        MethodEntry m = method(cf, "main");
        int before = countCalls(cf, m, false);
        SSA ssa = new SSA(cf.getConstPool());
        ssa.lower(ssa.lift(m), m);
        ClassFactory.computeFrames(cf);
        assertEquals(before, countCalls(cf, m, false), "IR lift->lower must preserve every call");
    }

    /** The script removes every print of a method, those inside its lambdas included, with the calls that made the printed value, and every other call survives. */
    @Test
    public void removesEveryPrint() throws Exception
    {
        for (String[] target : new String[][]{{"osrs/dev/Logger", "log", "0"}, {"osrs/dev/Main", "main", "3"}})
        {
            ProjectModel project = new ProjectModel();
            project.setClassPool(new ClassPool());
            try (JarFile jar = new JarFile(new File("DemoJar.jar")))
            {
                project.getClassPool().loadJar(jar);
            }
            ClassEntryModel entry = project.addClass(project.getClassPool().get(target[0]));
            MethodEntry before = method(entry.getClassFile(), target[1]);
            int prints = countCalls(entry.getClassFile(), before, true);
            int calls = countCalls(entry.getClassFile(), before, false);
            StringBuilder log = new StringBuilder();

            int mods = ScriptRunner.run(SCRIPT, Script.Mode.AST, project, null, ScriptRunner.Scope.METHOD, entry, entry.getMethod(before.getName(), before.getDesc()), log::append);

            MethodEntry after = method(entry.getClassFile(), target[1]);
            assertEquals(prints, mods, log.toString());
            assertEquals(0, countCalls(entry.getClassFile(), after, true));
            assertEquals(calls - prints - Integer.parseInt(target[2]), countCalls(entry.getClassFile(), after, false));
        }
    }

    private static MethodEntry method(ClassFile cf, String name)
    {
        return cf.getMethods().stream()
                .filter(x -> x.getName().equals(name) && x.getCodeAttribute() != null)
                .findFirst().orElseThrow();
    }

    private static int countCalls(ClassFile cf, MethodEntry method, boolean printlnOnly)
    {
        BlockStmt body = MethodRecoverer.recoverMethod(new RecoveryLifter(cf.getConstPool()).lift(method), method);
        int[] n = {0};
        ASTEditor editor = new ASTEditor(body, method.getName(), method.getDesc(), cf.getClassName());
        editor.onMethodCall((ctx, call) ->
        {
            boolean isPrint = "java/io/PrintStream".equals(call.getOwnerClass())
                    && ("println".equals(call.getMethodName()) || "print".equals(call.getMethodName()));
            if (!printlnOnly || isPrint)
            {
                n[0]++;
            }
            return Replacement.keep();
        });
        editor.apply();
        return n[0];
    }
}
