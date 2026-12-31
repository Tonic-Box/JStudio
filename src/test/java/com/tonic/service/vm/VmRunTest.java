package com.tonic.service.vm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.arguments.CallResolver;
import com.tonic.service.vm.arguments.FuzzOptions;
import com.tonic.service.vm.arguments.ObjectFactory;
import com.tonic.service.vm.arguments.ObjectFactory.ConstructorCall;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import com.tonic.service.vm.heap.HeapRecorder;
import com.tonic.service.vm.heap.model.HeapObject;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.service.vm.testgen.FuzzResult;
import com.tonic.service.vm.testgen.MethodFuzzer;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("methods run in the VM with the arguments, limits and records the tools promise")
class VmRunTest
{

    private static final String COUNTER = "package a;\n"
            + "public class Counter {\n"
            + "    private static int runs;\n"
            + "    private final int base;\n"
            + "    public Counter(int base) { this.base = base; }\n"
            + "    public int add(int x) { return base + x; }\n"
            + "    public static int first(int[] xs) { return xs[0]; }\n"
            + "    public static int narrow(short s, char c) { return s + c; }\n"
            + "    public static Object same(Object value) { return value; }\n"
            + "    public static int nextRun() { return ++runs; }\n"
            + "    public static int viaHelper() { return helper() + 1; }\n"
            + "    private static int helper() { return 6; }\n"
            + "    public static void say(String text) { System.out.println(text); }\n"
            + "    public static void forever() { while (true) { runs++; } }\n"
            + "    public static Node[] nodes(int count) { Node[] all = new Node[count]; for (int i = 0; i < count; i++) { all[i] = new Node(i); } return all; }\n"
            + "    public static String pick(int x) { return \"int\"; }\n"
            + "    public static String pick(long x) { return \"long\"; }\n"
            + "    public static String pick(String x) { return \"String\"; }\n"
            + "    public static String pick(Object x) { return \"Object\"; }\n"
            + "    static class Node { int id; Node(int id) { this.id = id; } }\n"
            + "}\n";

    @TempDir
    Path dir;

    private CompiledProject project;

    @BeforeEach
    void setUp() throws Exception
    {
        project = new CompiledProject(dir, "Counter", COUNTER);
    }

    @AfterEach
    void tearDown()
    {
        project.close();
    }

    private IsolatedRun prepare(String method, boolean stubbed, Object... arguments)
    {
        return new IsolatedRun(new CallArguments(project.method("a/Counter", method), null, arguments), stubbed);
    }

    private Object returned(String method, Object... arguments)
    {
        ExecutionResult result = prepare(method, false, arguments).execute(null);
        assertTrue(result.isSuccess(), result.getFailure());
        return result.getReturnValue();
    }

    @Test
    @DisplayName("arguments arrive as the declared types, and what cannot be passed fails the run")
    void argumentsAreConverted()
    {
        assertEquals(7, returned("first", (Object) new int[]{7, 8}));
        assertEquals(9, returned("first", (Object) new Object[]{9}));
        assertEquals((short) 70000 + 65, returned("narrow", 70000, 65));
        assertEquals(5L, returned("same", 5L));

        assertFalse(prepare("first", false, new StringBuilder("x")).execute(null).isSuccess());
    }

    @Test
    @DisplayName("a run sees nothing of the one before, answers calls with defaults when stubbed, and hands over what was printed")
    void runsAreIsolated()
    {
        assertEquals(1, returned("nextRun"));
        assertEquals(1, returned("nextRun"));
        assertEquals(1, prepare("viaHelper", true).execute(null).getReturnValue());

        ExecutionResult traced = prepare("viaHelper", false).trace();
        assertEquals(7, traced.getReturnValue());
        assertEquals(List.of("viaHelper", "helper"), traced.getMethodCalls().stream().map(call -> call.getMethodName()).collect(Collectors.toList()));

        assertEquals("hi" + System.lineSeparator(), prepare("say", false, "hi").execute(null).getStandardOutput());
    }

    @Test
    @DisplayName("an endless run ends when it is stopped")
    void runStops()
    {
        new VmLimits(100, Long.MAX_VALUE).save();
        IsolatedRun run = prepare("forever", false);
        CompletableFuture<ExecutionResult> result = CompletableFuture.supplyAsync(() -> run.execute(null));

        assertTimeoutPreemptively(Duration.ofSeconds(20), () ->
        {
            Thread.sleep(500);
            assertFalse(result.isDone());
            run.stop();
            assertFalse(result.get().isSuccess());
        });
    }

    @Test
    @DisplayName("a typed call runs the overload Java would choose")
    void overloadsAreResolved() throws Exception
    {
        assertEquals("int", pick("5"));
        assertEquals("long", pick("5L"));
        assertEquals("String", pick("\"5\""));
        assertEquals("Object", pick("2.5"));

        assertThrows(ValueParseException.class, () -> CallResolver.resolve(project.getPool(), "a/Counter", "add", List.of("1")));
        assertThrows(ValueParseException.class, () -> pick("five"));
    }

    private Object pick(String argument) throws ValueParseException
    {
        return new IsolatedRun(CallResolver.resolve(project.getPool(), "a/Counter", "pick", List.of(argument)), false).execute(null).getReturnValue();
    }

    @Test
    @DisplayName("a value is read back as it was written, and text that is not a value of the type is refused")
    void valuesAreParsed() throws Exception
    {
        assertEquals("a\"\n", ValueParser.parse(ValueParser.describe("a\"\n"), "Ljava/lang/String;"));
        assertEquals((byte) -1, ValueParser.parse("-1", "B"));
        assertEquals(255, ValueParser.parse("0xFF", "I"));

        for (String wrong : List.of("300", "x", "", "1.5"))
        {
            assertThrows(ValueParseException.class, () -> ValueParser.parse(wrong, "B"), wrong);
        }
    }

    @Test
    @DisplayName("an instance method is fuzzed on objects its constructor makes")
    void instanceMethodIsFuzzed()
    {
        ParamSpec receiver = ParamSpec.receiver(project.method("a/Counter", "add"), true);
        MethodFuzzer fuzzer = new MethodFuzzer(project.method("a/Counter", "add"), receiver, List.of(ParamSpec.fuzz("x", "I")), new FuzzOptions(2, true, false, true));

        List<FuzzResult> results = fuzzer.run(step ->
        {
        });

        assertEquals(fuzzer.getRunCount(), results.size());
        for (FuzzResult result : results)
        {
            int base = ((Number) ((ConstructorCall) result.getCall().getReceiver()).getArgs()[0]).intValue();
            int added = ((Number) result.getCall().getValues()[0]).intValue();
            assertEquals(base + added, result.getResult().getReturnValue());
        }
    }

    @Test
    @DisplayName("combining many long lists of values stays within the limit")
    void combinationsAreLimited()
    {
        List<Object> values = IntStream.range(0, 20).boxed().collect(Collectors.toList());

        assertEquals(15, ObjectFactory.combinations(Collections.nCopies(8, values), 15).size());
    }

    @Test
    @DisplayName("heap forensics records what a run allocates, where, and what is written to it")
    void allocationsAreRecorded()
    {
        HeapRecorder recorder = new HeapRecorder(true, 1);

        assertTrue(prepare("nodes", false, 3).execute(recorder).isSuccess());

        assertEquals(3, recorder.getClassCounts().get("a/Counter$Node"));
        HeapObject last = recorder.getObjects("a/Counter$Node").get(2);
        assertEquals("Counter.nodes", last.getLocation().getMethod());
        assertEquals("id", last.getWrites().get(0).getTarget());
        assertEquals(2, last.getWrites().get(0).getNewValue());
    }
}
