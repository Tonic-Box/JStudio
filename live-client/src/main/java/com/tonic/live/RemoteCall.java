package com.tonic.live;

import com.tonic.live.protocol.CodeResult;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Code that runs in the target on a thread of its own, for as long as it needs. */
public final class RemoteCall
{

    private static final long REACTION_SECONDS = 2;

    private final LiveConnection.Request request;

    RemoteCall(LiveConnection.Request request)
    {
        this.request = request;
    }

    /**
     * Waits until the code ends. Interrupting the waiting thread stops the code.
     *
     * @return how it ended
     * @throws InterruptedIOException if the thread was interrupted, telling whether the code ended
     * @throws IOException if the code could not be started or the connection ends
     */
    public CodeResult await() throws IOException
    {
        try
        {
            return request.await(CodeResult::read, TimeUnit.DAYS.toSeconds(365));
        }
        catch (InterruptedException e)
        {
            stop();
            boolean reacted = endsSoon();
            Thread.currentThread().interrupt();
            throw new InterruptedIOException(reacted ? "Stopped" : "The code was asked to stop but goes on in the target");
        }
        catch (TimeoutException e)
        {
            throw new IOException(e);
        }
        finally
        {
            request.forget();
        }
    }

    private boolean endsSoon() throws IOException
    {
        try
        {
            request.await(CodeResult::read, REACTION_SECONDS);
            return true;
        }
        catch (InterruptedException | TimeoutException e)
        {
            return false;
        }
    }

    /**
     * Interrupts the thread the code runs on. Code that never waits and never looks at the interruption goes on; Java has no way to end it from outside.
     *
     * @throws IOException if the connection has ended
     */
    public void stop() throws IOException
    {
        request.interrupt();
    }
}
