package com.tonic.service.vm.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.service.vm.CompiledProject;
import com.tonic.service.vm.IsolatedRun;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.arguments.ObjectFactory.ConstructorCall;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.service.vm.model.MethodCall;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("tests generated from runs in the VM compile and pass on a real JVM")
class TestCaseGeneratorTest
{

    private static final String TARGET = "package a;\n"
            + "public class Target {\n"
            + "    private final int base;\n"
            + "    public Target(int base) { this.base = base; }\n"
            + "    public int add(int x) { return base + x; }\n"
            + "    public static float mix(short s, char c, double d, byte b) { return s + c + (float) d + b; }\n"
            + "    public static String echo(String s, int[] xs, String[] ys) { return s + xs.length + ys.length; }\n"
            + "    public static boolean flag(boolean z) { return z; }\n"
            + "    public static long big(long j) { return j; }\n"
            + "    public static double[] pair(double a) { return new double[]{a, a}; }\n"
            + "    public static Object make() { return new Object(); }\n"
            + "    public static Integer unwrap(Integer boxed) { return boxed; }\n"
            + "    public static String pick(String s) { return \"string\"; }\n"
            + "    public static String pick(Object s) { return \"object\"; }\n"
            + "    public static void fail(char c) { throw new Refused(); }\n"
            + "    private static int secret(int x) { return x; }\n"
            + "    private static class Refused extends ArithmeticException { }\n"
            + "    public class Inner { final int more; public Inner(int more) { this.more = more; } public int sum() { return base + more; } }\n"
            + "}\n";

    @TempDir
    Path dir;

    private CompiledProject project;

    @BeforeEach
    void setUp() throws Exception
    {
        project = new CompiledProject(dir, "Target", TARGET);
    }

    @AfterEach
    void tearDown()
    {
        project.close();
    }

    private TestCase run(String className, String method, Object receiver, Object... arguments)
    {
        CallArguments call = new CallArguments(project.method(className, method), receiver, arguments);
        return TestCase.of(call, new IsolatedRun(call, false).execute(null));
    }

    private List<TestCase> runEverything()
    {
        ConstructorCall target = new ConstructorCall("a/Target", "(I)V", new Object[]{5});
        ConstructorCall inner = new ConstructorCall("a/Target$Inner", "(La/Target;I)V", new Object[]{target, 2});
        List<TestCase> cases = new ArrayList<>();
        cases.add(run("a/Target", "add", target, 3));
        cases.add(run("a/Target", "mix", null, 3, 'A', 1.5, 2));
        cases.add(run("a/Target", "echo", null, "q\"\n\u00e9\\", new Object[]{1, 2}, new String[]{null}));
        cases.add(run("a/Target", "flag", null, true));
        cases.add(run("a/Target", "big", null, Long.MIN_VALUE));
        cases.add(run("a/Target", "pair", null, Double.NaN));
        cases.add(run("a/Target", "make", null));
        cases.add(run("a/Target", "unwrap", null, 5));
        cases.add(run("a/Target", "pick", null, (Object) null));
        cases.add(run("a/Target", "fail", null, '\''));
        cases.add(run("a/Target$Inner", "sum", inner));
        return cases;
    }

    @Test
    @DisplayName("for typed values, arrays, inner classes and exceptions")
    void generatedTestsPass() throws Exception
    {
        List<TestCase> cases = runEverything();

        TestCaseGenerator.GeneratedTest test = new TestCaseGenerator(project.getPool()).generate(cases, TestCaseGenerator.JUnitVersion.JUNIT5, "TargetTest", "testTarget");

        assertEquals(List.of(), test.getLeftOut());
        project.compile("TargetTest", test.getCode());
        assertEquals(cases.size(), runTests());
    }

    private int runTests() throws Exception
    {
        try (URLClassLoader loader = new URLClassLoader(new URL[]{dir.toUri().toURL()}, getClass().getClassLoader()))
        {
            Class<?> testClass = loader.loadClass("a.TargetTest");
            Object instance = testClass.getDeclaredConstructor().newInstance();
            List<Method> tests = Arrays.stream(testClass.getDeclaredMethods()).filter(method -> method.getName().startsWith("testTarget")).collect(Collectors.toList());
            for (Method test : tests)
            {
                test.setAccessible(true);
                test.invoke(instance);
            }
            return tests.size();
        }
    }

    @Test
    @DisplayName("what source cannot repeat is left out with the reason")
    void unrepeatableRunsAreLeftOut()
    {
        TestCaseGenerator generator = new TestCaseGenerator(project.getPool());
        List<TestCase> cases = List.of(run("a/Target", "secret", null, 1), run("a/Target", "flag", null, false));

        TestCaseGenerator.GeneratedTest test = generator.generate(cases, TestCaseGenerator.JUnitVersion.JUNIT5, "TargetTest", "testTarget");

        assertEquals(1, test.getTestCount());
        assertTrue(test.getCode().contains("// Left out secret(1): secret is private"), test.getCode());

        MethodCall traced = new MethodCall("a/Target", "add", "(I)I", new Object[]{1}, false, 0);
        assertThrows(IllegalArgumentException.class, () -> TestCase.of(traced));
        CallArguments unfinished = new CallArguments(project.method("a/Target", "flag"), null, true);
        assertThrows(IllegalArgumentException.class, () -> TestCase.of(unfinished, ExecutionResult.notRun("stopped")));
    }
}
