package com.tonic.service.live.trace;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.live.debug.DebugConnector;
import com.tonic.live.protocol.LiveEvent;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.service.OpenedProject;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.BreakpointService;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.service.live.LiveAttachService;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.service.vm.CompiledProject;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.util.Opcode;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("the calls of chosen methods of an attached program")
@Timeout(60)
class MethodTracerTest
{

    private static final String SHOP = "package a;\n"
            + "public class Shop {\n"
            + "    private final int fee;\n"
            + "    Shop(int fee) { this.fee = fee; }\n"
            + "    int price(int amount, String what) {\n"
            + "        if (amount < 0) { throw new IllegalArgumentException(\"no \" + what); }\n"
            + "        return amount * 3 + fee;\n"
            + "    }\n"
            + "    static long steps(long count) { return count == 0 ? 0 : 1 + steps(count - 1); }\n"
            + "    public static void main(String[] args) throws Exception {\n"
            + "        java.util.Scanner in = new java.util.Scanner(System.in);\n"
            + "        System.out.println(\"ready\");\n"
            + "        while (in.hasNextInt()) {\n"
            + "            try { System.out.println(new Shop(1).price(in.nextInt(), \"tea\") + steps(1)); }\n"
            + "            catch (IllegalArgumentException e) { System.out.println(e.getMessage()); }\n"
            + "        }\n"
            + "    }\n"
            + "}\n";
    private static final MemberName PRICE = new MemberName("a/Shop", "price", "(ILjava/lang/String;)I");

    @TempDir
    Path dir;

    private final CallLog log = new CallLog();
    private CompiledProject compiled;
    private Process process;
    private BufferedReader output;
    private DebugSession debugger;
    private LiveProject live;

    @BeforeEach
    void setUp() throws Exception
    {
        compiled = new CompiledProject(dir, "Shop", SHOP);
        OpenedProject opened = OpenedProject.read(dir.resolve("a/Shop.class").toFile(), null, ProjectService.ProgressCallback.NONE);
        opened.makeCurrent();
        ProjectModel project = opened.getProject();
        LiveNames names = new LiveNames(project);
        try (DebugConnector.Listening port = DebugConnector.listen())
        {
            process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), port.getVmOption(), "-cp", dir.toString(), "a.Shop").redirectErrorStream(true).start();
            debugger = DebugService.getInstance().open(port.accept(30), "Shop", names);
        }
        output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        assertEquals("ready", output.readLine());
        live = new LiveProject(LiveAttachService.getInstance().connect(String.valueOf(process.pid())), names);
        LiveAttachService.getInstance().adopt(live);
        live.getSession().addEventListener(event ->
        {
            if (event.getKind() == LiveEvent.Kind.CALLS)
            {
                log.add(event.getCalls());
            }
        });
    }

    @AfterEach
    void tearDown()
    {
        debugger.close();
        LiveAttachService.getInstance().detach();
        process.destroy();
        compiled.close();
        ProjectDatabaseService.getInstance().close();
        LocalHistoryService.getInstance().detach();
    }

    @Test
    @DisplayName("are reported with what they were given and how they ended, until the class gets its own code back")
    void reportsCalls() throws Exception
    {
        byte[] before = live.getSession().fetchClassBytes("a/Shop");
        List<MemberName> methods = List.of(PRICE, new MemberName("a/Shop", "steps", "(J)J"), new MemberName("a/Shop", "<init>", "(I)V"));

        assertEquals(Map.of(), live.getTracer().trace(methods, 100));
        assertEquals("8", answer("2"));
        assertEquals("no tea", answer("-1"));
        await(() -> log.getCalls().size() == 6 && log.getCalls().stream().allMatch(call -> call.getEnd() != null));

        assertEquals(List.of("<init>[1] null", "price[2, \"tea\"] 7", "steps[1] 1", " steps[0] 0", "<init>[1] null", "price[-1, \"tea\"] java.lang.IllegalArgumentException \"no tea\""), log.getCalls().stream().map(MethodTracerTest::describe).collect(Collectors.toList()));
        assertArrayEquals(before, live.getSession().fetchClassBytes("a/Shop"));

        live.getTracer().stop(methods);
        assertEquals("11", answer("3"));
        assertEquals(List.of(), live.getTracer().getMethods());
        assertEquals(6, log.getTotal());
    }

    @Test
    @DisplayName("are only counted when there are more in a second than was asked for")
    void countsCallsBeyondTheMost() throws Exception
    {
        live.getTracer().trace(List.of(PRICE), 1);
        send(" 1".repeat(200));
        await(() -> log.getTotal() + log.getLeftOut() == 200);

        assertTrue(log.getLeftOut() > 100, "only " + log.getLeftOut() + " of 200 calls were left out");
    }

    @Test
    @DisplayName("do not keep the debugger from stopping in the traced methods and showing them as they are")
    void worksWithDebugger() throws Exception
    {
        List<Instruction> code = new CodeWriter(live.getProject().getClass("a/Shop").getMethod("price", PRICE.getDescriptor()).getMethodEntry()).getInstructionList();
        List<CodePlace> places = code.stream().dropWhile(instruction -> instruction.getOpcode() != Opcode.IMUL.getCode()).map(instruction -> new CodePlace(PRICE, instruction.getOffset())).collect(Collectors.toList());
        live.getTracer().trace(List.of(PRICE), 100);
        BreakpointService.getInstance().toggle(places.get(0));
        SwingUtilities.invokeAndWait(debugger::pause);
        await(debugger::isPaused);
        debugger.resume();
        send("5");

        for (CodePlace place : places)
        {
            await(debugger::isPaused);
            assertEquals(place, debugger.getFrames().get(0).getPlace());
            assertTrue(debugger.getFrames().get(0).isOfCurrentCode());
            debugger.step(Move.INSTRUCTION);
        }
        await(debugger::isPaused);
        assertEquals("main", debugger.getFrames().get(0).getPlace().getMethod().getName());

        debugger.resume();
        assertEquals("17", output.readLine());
    }

    private void send(String line) throws IOException
    {
        process.getOutputStream().write((line + "\n").getBytes(StandardCharsets.UTF_8));
        process.getOutputStream().flush();
    }

    private String answer(String line) throws Exception
    {
        send(line);
        return output.readLine();
    }

    private static String describe(TracedCall call)
    {
        String ended = call.getEnd().getThrown().isEmpty() ? "" : call.getEnd().getThrown() + " ";
        return " ".repeat(call.getStart().getDepth()) + call.getStart().getMethodName() + call.getStart().getArguments() + " " + ended + call.getEnd().getValue();
    }

    private static void await(BooleanSupplier condition) throws InterruptedException
    {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!condition.getAsBoolean())
        {
            assertTrue(System.nanoTime() < deadline, "nothing happened for 10 seconds");
            Thread.sleep(10);
        }
    }
}
