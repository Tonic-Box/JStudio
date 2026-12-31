package com.tonic.live.protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import lombok.Getter;

/** One message on the connection: its type, the number that ties a reply to its request, and its body. */
@Getter
public final class Frame
{

    private static final int HEADER = 1 + Integer.BYTES;

    private final int type;
    /** The request's number, or 0 for a message that is no reply and expects none. */
    private final int id;
    private final byte[] body;

    private Frame(int type, int id, byte[] body)
    {
        this.type = type;
        this.id = id;
        this.body = body;
    }

    /**
     * Creates a message.
     *
     * @param type the message type
     * @param id the request's number, or 0 for none
     * @param body the body
     */
    public Frame(int type, int id, WireWriter body)
    {
        this(type, id, body.toBytes());
    }

    /** @return a reader at the start of the body */
    public WireReader reader()
    {
        return new WireReader(body);
    }

    /**
     * Waits for the next message.
     *
     * @param in the connection
     * @return the message
     * @throws IOException if the connection ends or what comes is no message
     */
    public static Frame read(DataInputStream in) throws IOException
    {
        int length = in.readInt();
        if (length < HEADER || length > HEADER + WireWriter.LARGEST)
        {
            throw new IOException("Not a message of JStudio's live connection");
        }
        int type = in.readUnsignedByte();
        int id = in.readInt();
        byte[] body = new byte[length - HEADER];
        in.readFully(body);
        return new Frame(type, id, body);
    }

    /**
     * Sends the message; messages sent at the same time do not mix.
     *
     * @param out the connection
     * @throws IOException if the connection fails
     */
    public void write(DataOutputStream out) throws IOException
    {
        synchronized (out)
        {
            out.writeInt(HEADER + body.length);
            out.writeByte(type);
            out.writeInt(id);
            out.write(body);
            out.flush();
        }
    }
}
