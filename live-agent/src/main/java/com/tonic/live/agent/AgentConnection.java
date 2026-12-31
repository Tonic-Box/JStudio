package com.tonic.live.agent;

import com.tonic.live.protocol.AccessToken;
import com.tonic.live.protocol.AgentInfo;
import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.Frame;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.WireWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/** The connection to one JStudio and everything done for it, which all ends with it. Ordinary requests are carried out one after the other; code that was sent runs beside them. */
final class AgentConnection
{

    /** The debugger lets threads whose names begin with this go on while the program is paused. */
    private static final String THREAD = "jstudio-live-java-agent";

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final Map<Integer, RequestHandler> handlers = new HashMap<>();
    private final List<Runnable> endings = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> thread(task, "-worker"));
    private final ExecutorService events = Executors.newSingleThreadExecutor(task -> thread(task, "-events"));
    private final CodeRunner code;
    private int capabilities;

    private AgentConnection(Socket socket, Instrumentation instrumentation) throws IOException
    {
        this.socket = socket;
        this.in = new DataInputStream(socket.getInputStream());
        this.out = new DataOutputStream(socket.getOutputStream());
        LoadedClasses classes = new LoadedClasses(instrumentation, this::sendLoaded);
        classes.register(handlers);
        new RuntimeInfo().register(handlers);
        new Statics(classes).register(handlers);
        LiveObjects objects = new LiveObjects(classes);
        objects.register(handlers);
        ValueScan scan = new ValueScan(classes);
        scan.register(handlers);
        MethodTrace trace = new MethodTrace(instrumentation, classes, calls -> send(LiveProtocol.EVT_CALLS, calls::write));
        trace.register(handlers);
        endings.addAll(List.of(classes::close, scan::close, trace::close));
        if (RuntimeInfo.hasFlightRecorder())
        {
            Recorder recorder = new Recorder();
            recorder.register(handlers);
            endings.add(recorder::close);
            capabilities |= LiveProtocol.CAP_JFR;
        }
        code = new CodeRunner(classes, this::answer);
    }

    /** Connects to JStudio and starts to serve it on a thread of its own. */
    static void open(int port, AccessToken token, Instrumentation instrumentation) throws IOException
    {
        Socket socket = new Socket(InetAddress.getLoopbackAddress(), port);
        socket.setTcpNoDelay(true);
        AgentConnection connection = new AgentConnection(socket, instrumentation);
        thread(() -> connection.serve(token), "").start();
    }

    static Thread thread(Runnable task, String suffix)
    {
        Thread thread = new Thread(task, THREAD + suffix);
        thread.setDaemon(true);
        return thread;
    }

    private void serve(AccessToken token)
    {
        try (socket)
        {
            greet(token);
            while (true)
            {
                receive(Frame.read(in));
            }
        }
        catch (IOException e)
        {
            end();
        }
    }

    private void greet(AccessToken token) throws IOException
    {
        AgentInfo info = new AgentInfo(token.getAgentHalf(), capabilities, Runtime.version().feature());
        WireWriter hello = new WireWriter();
        info.write(hello);
        new Frame(LiveProtocol.MSG_HELLO, 0, hello).write(out);
        if (!AccessToken.matches(token.getStudioHalf(), Frame.read(in).reader().string()))
        {
            throw new IOException("Not the JStudio that loaded this agent");
        }
    }

    private void end()
    {
        code.close();
        events.shutdownNow();
        worker.execute(() -> endings.forEach(Runnable::run));
        worker.shutdown();
    }

    private void receive(Frame request) throws IOException
    {
        switch (request.getType())
        {
            case LiveProtocol.MSG_CANCEL:
                code.interrupt(request.reader().i32());
                break;
            case LiveProtocol.MSG_EVAL:
            case LiveProtocol.MSG_INVOKE_STATIC:
                code.start(request);
                break;
            default:
                worker.execute(() -> answer(request, handlers.getOrDefault(request.getType(), AgentConnection::refuse)));
        }
    }

    private static void refuse(Object request, Object reply) throws RequestException
    {
        throw new RequestException("The target's Java cannot do this");
    }

    private void answer(Frame request, RequestHandler handler)
    {
        WireWriter reply = new WireWriter();
        int type = request.getType();
        try
        {
            handler.handle(request.reader(), reply);
        }
        catch (Throwable failure)
        {
            type = LiveProtocol.MSG_ERROR;
            reply = new WireWriter().string(RequestException.describe(failure));
        }
        send(new Frame(type, request.getId(), reply));
    }

    private void send(Frame frame)
    {
        try
        {
            frame.write(out);
        }
        catch (IOException e)
        {
            closeSocket();
        }
    }

    private void closeSocket()
    {
        try
        {
            socket.close();
        }
        catch (IOException e)
        {
            end();
        }
    }

    private void send(int type, Consumer<WireWriter> body)
    {
        WireWriter event = new WireWriter();
        body.accept(event);
        send(new Frame(type, 0, event));
    }

    private void sendLoaded(ClassBytes loaded)
    {
        try
        {
            events.execute(() -> send(LiveProtocol.EVT_CLASS_LOADED, loaded::write));
        }
        catch (RejectedExecutionException e)
        {
            closeSocket();
        }
    }
}
