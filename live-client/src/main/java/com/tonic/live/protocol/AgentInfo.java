package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Getter;

/** What the agent says about itself and the program it is in, as the first message on the connection. */
@Getter
public final class AgentInfo
{
    private final int version;
    private final String proof;
    private final int capabilities;
    /** The feature release of the target's Java, such as 17. */
    private final int javaRelease;

    /**
     * Creates the introduction of an agent of this protocol version.
     *
     * @param proof the agent's half of the access token
     * @param capabilities the agent's capability bits
     * @param javaRelease the feature release of the target's Java
     */
    public AgentInfo(String proof, int capabilities, int javaRelease)
    {
        this(LiveProtocol.VERSION, proof, capabilities, javaRelease);
    }

    private AgentInfo(int version, String proof, int capabilities, int javaRelease)
    {
        this.version = version;
        this.proof = proof;
        this.capabilities = capabilities;
        this.javaRelease = javaRelease;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i32(version).string(proof).i32(capabilities).i32(javaRelease);
    }

    /**
     * Reads what write wrote; only the version and the proof when the agent speaks another version.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static AgentInfo read(WireReader from) throws IOException
    {
        int version = from.i32();
        String proof = from.string();
        return version == LiveProtocol.VERSION ? new AgentInfo(version, proof, from.i32(), from.i32()) : new AgentInfo(version, proof, 0, 0);
    }
}
