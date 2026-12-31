package com.tonic.service.debug;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.live.debug.DebugConnector;
import com.tonic.model.Breakpoint;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.service.OpenedProject;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.service.live.LiveNames;
import com.tonic.service.vm.CompiledProject;
import com.tonic.service.vm.DebuggedRun;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.NopInstruction;
import com.tonic.yabr.util.Opcode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("a program is debugged the same way in JStudio's own VM and in another JVM")
@Timeout(60)
class DebugSessionTest
{

    private static final String TILL = "package a;\n"
            + "public class Till {\n"
            + "    private int total;\n"
            + "    private int add(int price) {\n"
            + "        int tax = price / 5;\n"
            + "        total += price + tax;\n"
            + "        return total;\n"
            + "    }\n"
            + "    public static void main(String[] args) {\n"
            + "        Till till = new Till();\n"
            + "        for (int price = 10; price < 40; price += 10) { till.add(price); }\n"
            + "        System.out.println(\"sum \" + till.total);\n"
            + "    }\n"
            + "}\n";
    private static final MemberName ADD = new MemberName("a/Till", "add", "(I)I");

    @TempDir
    Path dir;

    private CompiledProject compiled;
    private ProjectModel project;
    private DebugSession session;

    @BeforeEach
    void setUp() throws Exception
    {
        compiled = new CompiledProject(dir, "Till", TILL);
        OpenedProject opened = OpenedProject.read(dir.resolve("a/Till.class").toFile(), null, ProjectService.ProgressCallback.NONE);
        opened.makeCurrent();
        project = opened.getProject();
        int afterTax = new CodeWriter(project.getClass("a/Till").getMethod("add", "(I)I").getMethodEntry()).getInstructionList().stream().filter(instruction -> instruction.getOpcode() == Opcode.ISTORE_2.getCode()).findFirst().orElseThrow().getOffset() + 1;
        ProjectDatabaseService.getInstance().getDatabase().getBreakpoints().setAll(List.of(new Breakpoint(new CodePlace(ADD, afterTax), true)));
    }

    @AfterEach
    void tearDown()
    {
        session.close();
        compiled.close();
        ProjectDatabaseService.getInstance().close();
        LocalHistoryService.getInstance().detach();
    }

    @Test
    @DisplayName("in JStudio's own VM")
    void ownVm() throws Exception
    {
        session = new DebuggedRun(project, new CallArguments(project.getClass("a/Till").getMethod("main", "([Ljava/lang/String;)V").getMethodEntry(), null, new Object[]{null}), false).start();
        awaitStop();
        session.resume();

        assertEquals("sum 152", debug());
    }

    @Test
    @DisplayName("in another JVM")
    void otherJvm() throws Exception
    {
        try (DebugConnector.Listening port = DebugConnector.listen())
        {
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            Process process = new ProcessBuilder(java, port.getVmOption(), "-cp", dir.toString(), "a.Till").redirectErrorStream(true).start();
            session = DebugService.getInstance().open(port.accept(30), "Till", new LiveNames(project));
            debug();

            assertEquals("sum 152", new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    @Test
    @DisplayName("but not where another JVM runs other code than the project has, as an offset means something else there")
    void breakpointInOtherCode() throws Exception
    {
        CodeWriter changed = new CodeWriter(project.getClass("a/Till").getMethod("add", "(I)I").getMethodEntry());
        changed.insertInstruction(0, new NopInstruction(Opcode.NOP.getCode(), 0));
        changed.write();
        try (DebugConnector.Listening port = DebugConnector.listen())
        {
            String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
            Process process = new ProcessBuilder(java, port.getVmOption(), "-cp", dir.toString(), "a.Till").redirectErrorStream(true).start();
            session = DebugService.getInstance().open(port.accept(30), "Till", new LiveNames(project));
            await(DebugSession::isEnded);

            assertEquals("sum 72", new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip());
        }
    }

    /** Stops in the first two of the three calls, looks around and changes the second price from 20 to 100. */
    private String debug() throws Exception
    {
        awaitStop();
        assertEquals(DebugStop.Reason.BREAKPOINT, session.getReason());
        assertEquals(List.of("add", "main"), methods());
        assertEquals("10", variable(1).getValue());
        assertEquals("2", variable(2).getValue());
        assertEquals("0", total());

        step(Move.OVER);
        assertEquals("12", total());
        assertEquals(List.of("add", "main"), methods());
        step(Move.OUT);
        assertEquals(List.of("main"), methods());

        session.resume();
        awaitStop();
        session.assign(variable(1), "100").get(10, TimeUnit.SECONDS);
        ProjectDatabaseService.getInstance().getDatabase().getBreakpoints().setAll(List.of());
        DebugService.getInstance().breakpointsChanged();
        session.resume();
        await(DebugSession::isEnded);
        String output = session.getOutput();
        return output == null ? null : output.strip();
    }

    private void step(Move move) throws InterruptedException
    {
        session.step(move, place -> SourceLines.around(project, place));
        awaitStop();
    }

    private void awaitStop() throws InterruptedException
    {
        await(DebugSession::isPaused);
    }

    private void await(Predicate<DebugSession> state) throws InterruptedException
    {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!state.test(session) && System.nanoTime() < end)
        {
            Thread.sleep(5);
        }
        assertTrue(state.test(session), "the program is " + session.getState());
    }

    private List<String> methods()
    {
        return session.getFrames().stream().map(frame -> frame.getPlace().getMethod().getName()).collect(Collectors.toList());
    }

    private Variable variable(int index) throws Exception
    {
        return session.variablesOf(session.getFrames().get(0)).get(10, TimeUnit.SECONDS).get(index);
    }

    private String total() throws Exception
    {
        return session.partsOf(variable(0)).get(10, TimeUnit.SECONDS).get(0).getValue();
    }
}
