package com.tonic.live;

import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.Frame;
import com.tonic.live.protocol.LiveEvent;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.TracedCalls;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.UncheckedIOException;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** The connection to one agent. Every reply carries the number of its request, so requests of several threads may overlap and one that is given up does not disturb the others. */
final class LiveConnection implements Closeable
{

    private static final long REPLY_SECONDS = 300;
    private static final String ENDED = "The connection to the target has ended";

    private final Socket socket;
    private final DataInputStream in;
    private final DataOutputStream out;
    private final AtomicInteger numbers = new AtomicInteger();
    private final Map<Integer, CompletableFuture<Frame>> pending = new ConcurrentHashMap<>();
    private final List<Consumer<LiveEvent>> listeners = new CopyOnWriteArrayList<>();
    private final ExecutorService events = Executors.newSingleThreadExecutor(task -> daemon(task, "live-agent-events"));
    private volatile boolean ended;
    private volatile boolean closed;

    LiveConnection(Socket socket, DataInputStream in, DataOutputStream out)
    {
        this.socket = socket;
        this.in = in;
        this.out = out;
        daemon(this::readAll, "live-agent-reader").start();
    }

    private static Thread daemon(Runnable task, String name)
    {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        return thread;
    }

    /** One request that was sent. */
    final class Request
    {
        private final int id = numbers.incrementAndGet();
        private final CompletableFuture<Frame> answer = new CompletableFuture<>();

        private Request(int type, Consumer<WireWriter> body) throws IOException
        {
            WireWriter content = new WireWriter();
            try
            {
                body.accept(content);
            }
            catch (UncheckedIOException e)
            {
                throw e.getCause();
            }
            pending.put(id, answer);
            try
            {
                send(new Frame(type, id, content));
            }
            catch (IOException e)
            {
                forget();
                throw e;
            }
        }

        /**
         * Waits for the reply.
         *
         * @param reply reads the reply's body
         * @param seconds how long to wait
         * @return what was read
         * @throws InterruptedException if the thread is interrupted; the request goes on
         * @throws TimeoutException if there is no reply in time; the request goes on
         * @throws IOException if the agent reports an error or the connection ends
         */
        <T> T await(WireReader.ItemReader<T> reply, long seconds) throws InterruptedException, TimeoutException, IOException
        {
            Frame frame;
            try
            {
                frame = answer.get(seconds, TimeUnit.SECONDS);
            }
            catch (ExecutionException e)
            {
                throw new IOException(e.getCause().getMessage(), e.getCause());
            }
            if (frame.getType() == LiveProtocol.MSG_ERROR)
            {
                throw new IOException(frame.reader().string());
            }
            return reply.read(frame.reader());
        }

        /** Asks the agent to interrupt the code this request runs. */
        void interrupt() throws IOException
        {
            send(new Frame(LiveProtocol.MSG_CANCEL, 0, new WireWriter().i32(id)));
        }

        /** Lets go of the request; a reply that still comes is dropped. */
        void forget()
        {
            pending.remove(id);
        }
    }

    Request start(int type, Consumer<WireWriter> body) throws IOException
    {
        return new Request(type, body);
    }

    <T> T request(int type, Consumer<WireWriter> body, WireReader.ItemReader<T> reply) throws IOException
    {
        Request request = start(type, body);
        try
        {
            return request.await(reply, REPLY_SECONDS);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the target");
        }
        catch (TimeoutException e)
        {
            throw new IOException("The target did not answer within " + REPLY_SECONDS + " seconds", e);
        }
        finally
        {
            request.forget();
        }
    }

    private void send(Frame frame) throws IOException
    {
        if (ended)
        {
            throw new IOException(ENDED);
        }
        try
        {
            frame.write(out);
        }
        catch (IOException e)
        {
            throw ended ? new IOException(ENDED, e) : e;
        }
    }

    void addEventListener(Consumer<LiveEvent> listener)
    {
        listeners.add(listener);
    }

    void removeEventListener(Consumer<LiveEvent> listener)
    {
        listeners.remove(listener);
    }

    private void readAll()
    {
        IOException reason;
        try
        {
            while (true)
            {
                accept(Frame.read(in));
            }
        }
        catch (IOException e)
        {
            reason = new IOException(ENDED, e);
        }
        ended = true;
        pending.values().forEach(answer -> answer.completeExceptionally(reason));
        if (!closed)
        {
            closeSocket();
            events.execute(() -> emit(LiveEvent.vmDeath()));
        }
        events.shutdown();
    }

    private void accept(Frame frame)
    {
        if (frame.getType() == LiveProtocol.EVT_CLASS_LOADED)
        {
            events.execute(() -> emit(frame, from ->
            {
                ClassBytes loaded = ClassBytes.read(from);
                return LiveEvent.classLoaded(loaded.getInternalName(), loaded.getBytes());
            }));
            return;
        }
        if (frame.getType() == LiveProtocol.EVT_CALLS)
        {
            events.execute(() -> emit(frame, from -> LiveEvent.calls(TracedCalls.read(from))));
            return;
        }
        CompletableFuture<Frame> answer = pending.get(frame.getId());
        if (answer != null)
        {
            answer.complete(frame);
        }
    }

    private void emit(Frame frame, WireReader.ItemReader<LiveEvent> event)
    {
        try
        {
            emit(event.read(frame.reader()));
        }
        catch (IOException e)
        {
            close();
        }
    }

    private void emit(LiveEvent event)
    {
        if (!closed)
        {
            listeners.forEach(listener -> listener.accept(event));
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
            ended = true;
        }
    }

    boolean isOpen()
    {
        return !closed && !ended;
    }

    /** Ends the connection, upon which the agent undoes what it did for it; no event is sent. */
    @Override
    public void close()
    {
        closed = true;
        closeSocket();
    }
}
