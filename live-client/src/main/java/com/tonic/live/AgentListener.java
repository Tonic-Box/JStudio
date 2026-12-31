package com.tonic.live;

import com.tonic.live.protocol.AccessToken;
import com.tonic.live.protocol.AgentInfo;
import com.tonic.live.protocol.Frame;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.WireWriter;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.Getter;

/** Waits for an agent to connect back to JStudio. The port exists until the listener is closed, can only be reached from this computer, and lets in only an agent that knows the token. */
public final class AgentListener implements Closeable
{

    private static final int GREETING_MILLIS = 5000;

    private final ServerSocket server;
    /** The secret the agent must know. */
    @Getter
    private final AccessToken token = AccessToken.random();

    private AgentListener(ServerSocket server)
    {
        this.server = server;
    }

    /**
     * Opens a free port.
     *
     * @return the listener
     * @throws IOException if there is none
     */
    public static AgentListener open() throws IOException
    {
        return new AgentListener(new ServerSocket(0, 4, InetAddress.getLoopbackAddress()));
    }

    /** @return the port the agent must connect to */
    public int getPort()
    {
        return server.getLocalPort();
    }

    /**
     * Waits for the agent and exchanges the token with it.
     *
     * @param pid the target process id
     * @param seconds how long to wait
     * @return the session
     * @throws IOException if no agent comes in time, it is of another version, or the listener is closed
     */
    public LiveSession accept(String pid, int seconds) throws IOException
    {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (true)
        {
            long left = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (left <= 0)
            {
                throw new IOException("The agent did not connect within " + seconds + " seconds. If another version of JStudio was attached to this program before, restart the program");
            }
            Optional<Socket> next = next((int) left);
            if (next.isEmpty())
            {
                continue;
            }
            Socket socket = next.get();
            try
            {
                LiveSession session = greet(pid, socket);
                if (session != null)
                {
                    return session;
                }
            }
            catch (IOException e)
            {
                socket.close();
                throw e;
            }
            socket.close();
        }
    }

    private Optional<Socket> next(int millis) throws IOException
    {
        try
        {
            server.setSoTimeout(millis);
            return Optional.of(server.accept());
        }
        catch (SocketTimeoutException e)
        {
            return Optional.empty();
        }
    }

    private LiveSession greet(String pid, Socket socket) throws IOException
    {
        socket.setSoTimeout(GREETING_MILLIS);
        socket.setTcpNoDelay(true);
        DataInputStream in = new DataInputStream(socket.getInputStream());
        AgentInfo info = readInfo(in);
        if (info == null || !AccessToken.matches(token.getAgentHalf(), info.getProof()))
        {
            return null;
        }
        if (info.getVersion() != LiveProtocol.VERSION)
        {
            throw new IOException("This program holds the agent of another version of JStudio. Restart the program to attach to it");
        }
        DataOutputStream out = new DataOutputStream(socket.getOutputStream());
        new Frame(LiveProtocol.MSG_HELLO, 0, new WireWriter().string(token.getStudioHalf())).write(out);
        socket.setSoTimeout(0);
        return new LiveSession(pid, info, new LiveConnection(socket, in, out));
    }

    private static AgentInfo readInfo(DataInputStream in)
    {
        try
        {
            Frame hello = Frame.read(in);
            return hello.getType() == LiveProtocol.MSG_HELLO ? AgentInfo.read(hello.reader()) : null;
        }
        catch (IOException e)
        {
            return null;
        }
    }

    @Override
    public void close() throws IOException
    {
        server.close();
    }
}
