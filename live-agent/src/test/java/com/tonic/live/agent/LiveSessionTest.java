package com.tonic.live.agent;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.jdi.Bootstrap;
import com.sun.jdi.VirtualMachine;
import com.sun.jdi.connect.AttachingConnector;
import com.sun.jdi.connect.Connector;
import com.sun.jdi.event.BreakpointEvent;
import com.sun.jdi.event.EventSet;
import com.sun.jdi.request.BreakpointRequest;
import com.sun.jdi.request.EventRequest;
import com.tonic.live.AgentListener;
import com.tonic.live.AttachLauncher;
import com.tonic.live.LiveSession;
import com.tonic.live.RemoteCall;
import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.CodeResult;
import com.tonic.live.protocol.FieldPage;
import com.tonic.live.protocol.LiveEvent;
import com.tonic.live.protocol.LiveField;
import com.tonic.live.protocol.LiveInstance;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.LoadedClass;
import com.tonic.live.protocol.ScanLocation;
import com.tonic.live.protocol.ScanQuery;
import com.tonic.live.protocol.StaticField;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.sample.Program;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@DisplayName("a session with the agent in another JVM")
@Timeout(60)
class LiveSessionTest
{

    private static final String AGENT = System.getProperty("agent.jar");
    private static final String PROGRAM = "com/tonic/sample/Program";

    private Process process;
    private BufferedReader output;
    private LiveSession session;

    @BeforeEach
    void attach() throws Exception
    {
        start();
        assertEquals("ready", output.readLine());
        session = LiveSession.attach(String.valueOf(process.pid()), AGENT);
    }

    private void start(String... options) throws IOException
    {
        List<String> command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
        command.addAll(List.of(options));
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), Program.class.getName()));
        process = new ProcessBuilder(command).redirectErrorStream(true).start();
        output = new BufferedReader(new InputStreamReader(process.getInputStream()));
    }

    @AfterEach
    void end() throws Exception
    {
        session.close();
        process.destroy();
        process.waitFor();
    }

    private String staticValue(String field) throws IOException
    {
        return session.getStatics(PROGRAM).stream().filter(each -> each.getName().equals(field)).map(StaticField::getValue).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("carries values of any length and reads them as Java writes them")
    void values() throws Exception
    {
        String text = "\u00fc\n".repeat(50_000);
        session.setStatic(PROGRAM, "text", "", text);
        assertEquals("\"" + "\u00fc\\n".repeat(50_000) + "\"", staticValue("text"));
        assertEquals("null", session.setStatic(PROGRAM, "text", "Ljava/lang/String;", "null"));
        assertEquals("255", session.setStatic(PROGRAM, "boxed", "", "0xFF"));
        assertThrows(IOException.class, () -> session.setStatic(PROGRAM, "exact", "", "many"));
    }

    @Test
    @DisplayName("does not initialize a class by looking at it")
    void initialization() throws Exception
    {
        List<StaticField> fields = session.getStatics(PROGRAM + "$Unused");
        assertEquals(LiveProtocol.STATIC_READONLY, fields.get(0).getKind());
        assertEquals("0", staticValue("initialized"));
    }

    @Test
    @DisplayName("gives the bytecode of every class, or the reason why not")
    void bytecode() throws Exception
    {
        List<String> names = session.listClasses().stream().map(LoadedClass::getInternalName).collect(Collectors.toList());
        assertEquals(names.size(), new HashSet<>(names).size());
        names.add(1, "no/such/Class");
        List<ClassBytes> classes = new ArrayList<>();
        session.fetchClasses(names, classes::addAll);
        assertEquals(names, classes.stream().map(ClassBytes::getInternalName).collect(Collectors.toList()));
        assertEquals(List.of("no/such/Class"), classes.stream().filter(each -> each.getError() != null).map(ClassBytes::getInternalName).collect(Collectors.toList()));
        assertEquals(0xCAFEBABE, ByteBuffer.wrap(session.fetchClassBytes(PROGRAM)).getInt());
    }

    @Test
    @DisplayName("leaves a debugger's breakpoints in place when it reads bytecode")
    void readingChangesNothing() throws Exception
    {
        end();
        start("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:0");
        String address = output.readLine();
        assertEquals("ready", output.readLine());
        session = LiveSession.attach(String.valueOf(process.pid()), AGENT);
        AttachingConnector connector = Bootstrap.virtualMachineManager().attachingConnectors().stream().filter(each -> each.name().equals("com.sun.jdi.SocketAttach")).findFirst().orElseThrow();
        Map<String, Connector.Argument> arguments = connector.defaultArguments();
        arguments.get("hostname").setValue("127.0.0.1");
        arguments.get("port").setValue(address.substring(address.lastIndexOf(' ') + 1).strip());
        VirtualMachine debugged = connector.attach(arguments);
        BreakpointRequest breakpoint = debugged.eventRequestManager().createBreakpointRequest(debugged.classesByName(Program.class.getName()).get(0).methodsByName("sum").get(0).locationOfCodeIndex(0));
        breakpoint.setSuspendPolicy(EventRequest.SUSPEND_NONE);
        breakpoint.enable();

        session.fetchClassBytes(PROGRAM);
        session.invokeStatic(PROGRAM, "sum", "([IJ)I", List.of("{1}", "3L")).await();

        EventSet events = debugged.eventQueue().remove(10_000);
        while (events != null && events.stream().noneMatch(BreakpointEvent.class::isInstance))
        {
            events.resume();
            events = debugged.eventQueue().remove(10_000);
        }
        assertNotNull(events);
    }

    @Test
    @DisplayName("runs code beside other requests, catches only its output, and stops it")
    void code() throws Exception
    {
        CodeResult sum = session.invokeStatic(PROGRAM, "sum", "([IJ)I", List.of("{1, 0x10}", "3L")).await();
        assertTrue(sum.isSuccess());
        assertEquals("20", sum.getResult());
        assertEquals("adding", sum.getOutput().strip());

        CodeResult failure = session.invokeStatic(PROGRAM, "fail", "()Ljava/util/List;", List.of()).await();
        assertFalse(failure.isSuccess());
        assertTrue(failure.getResult().startsWith("java.lang.IllegalStateException: on purpose"));

        RemoteCall waiting = session.invokeStatic(PROGRAM, "waitForever", "()V", List.of());
        assertTrue(session.getMetrics().getThreadCount() > 0);
        waiting.stop();
        assertTrue(waiting.await().getResult().startsWith("java.lang.InterruptedException"));
    }

    @Test
    @DisplayName("answers the next request rightly after one was given up")
    void givenUp() throws Exception
    {
        Thread.currentThread().interrupt();
        assertThrows(InterruptedIOException.class, () -> session.listClasses());
        assertTrue(Thread.interrupted());
        assertEquals("\"start\"", staticValue("text"));
    }

    @Test
    @DisplayName("tells whole numbers apart exactly and finds boxed ones")
    void scan() throws Exception
    {
        List<ScanLocation> exact = scan(LiveProtocol.SCAN_LONG, "9007199254740993");
        assertEquals(List.of("exact"), exact.stream().map(ScanLocation::getFieldName).collect(Collectors.toList()));
        List<ScanLocation> boxed = scan(LiveProtocol.SCAN_NUMBER, "4711");
        assertEquals("Ljava/lang/Integer;", boxed.get(0).getFieldDesc());
        session.scanFreeze(boxed.get(0).getId(), "12");
        session.setStatic(PROGRAM, "boxed", "", "13");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (!staticValue("boxed").equals("12"))
        {
            assertTrue(System.nanoTime() < deadline);
        }
    }

    private List<ScanLocation> scan(int type, String value) throws IOException
    {
        return session.scanFirst(ScanQuery.builder().valueType(type).scanKind(LiveProtocol.SCANKIND_EXACT).value(value).packagePrefix("com/tonic/sample/").userClassesOnly(true).maxVisited(1_000_000).maxMatches(100).pageSize(100).build()).getLocations();
    }

    @Test
    @DisplayName("shows and changes the parts of an object, telling hidden fields and elements apart")
    void objects() throws Exception
    {
        assertTrue(session.listInstances(PROGRAM + "$Shape", false, 10, 1_000_000, false).getInstances().isEmpty());
        List<LiveInstance> shapes = session.listInstances(PROGRAM + "$Shape", true, 10, 1_000_000, false).getInstances();
        assertEquals(1, shapes.size());
        long square = shapes.get(0).getHandleId();
        session.setInstanceField(square, Program.class.getName() + "$Shape", "size", "I", "7");
        List<LiveField> fields = session.instanceFields(square, 0, 10).getFields();
        assertEquals(List.of("2", "7"), fields.stream().filter(each -> each.getName().equals("size")).map(LiveField::getDisplay).collect(Collectors.toList()));
        long corners = fields.stream().filter(LiveField::isReference).findFirst().orElseThrow().getRefHandleId();
        assertEquals("21", session.setInstanceField(corners, "", "[1]", "I", "21"));
        FieldPage page = session.instanceFields(corners, 1, 2);
        assertEquals(4, page.getTotal());
        assertEquals(List.of("21", "30"), page.getFields().stream().map(LiveField::getDisplay).collect(Collectors.toList()));
    }

    @Test
    @DisplayName("leaves nothing behind, so that JStudio can attach again")
    void detach() throws Exception
    {
        session.setCaptureLoads(true);
        session.close();
        session = LiveSession.attach(String.valueOf(process.pid()), AGENT);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (agentThreads() > 2)
        {
            assertTrue(System.nanoTime() < deadline);
            Thread.sleep(20);
        }
        session.close();
        process.getOutputStream().write('\n');
        process.getOutputStream().close();
        assertEquals(0, process.waitFor());
        assertArrayEquals(new String[0], output.lines().toArray());
    }

    private long agentThreads() throws IOException
    {
        return session.getThreadStacks(0).stream().map(ThreadStack::getName).filter(name -> name.startsWith("jstudio")).count();
    }

    @Test
    @DisplayName("reports the end of the program and fails what is asked afterwards")
    void programEnds() throws Exception
    {
        CountDownLatch ended = new CountDownLatch(1);
        session.addEventListener(event ->
        {
            if (event.getKind() == LiveEvent.Kind.VM_DEATH)
            {
                ended.countDown();
            }
        });
        RemoteCall waiting = session.invokeStatic(PROGRAM, "waitForever", "()V", List.of());
        process.destroy();
        assertThrows(IOException.class, waiting::await);
        assertTrue(ended.await(10, TimeUnit.SECONDS));
        assertThrows(IOException.class, () -> session.listClasses());
    }

    @Test
    @DisplayName("is not opened to a stranger on the port")
    void stranger() throws Exception
    {
        try (AgentListener listener = AgentListener.open(); Socket stranger = new Socket(InetAddress.getLoopbackAddress(), listener.getPort()))
        {
            stranger.getOutputStream().write("GET / HTTP/1.1\r\n\r\n".getBytes());
            String pid = String.valueOf(process.pid());
            AttachLauncher.loadAgent(pid, AGENT, "port=" + listener.getPort() + ",token=" + listener.getToken());
            try (LiveSession second = listener.accept(pid, 10))
            {
                assertFalse(second.listClasses().isEmpty());
            }
        }
    }
}
