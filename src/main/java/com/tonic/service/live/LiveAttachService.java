package com.tonic.service.live;

import com.tonic.event.EventBus;
import com.tonic.event.events.LiveSessionEvent;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.LiveEvent;
import com.tonic.util.SafeFiles;
import lombok.Getter;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import javax.swing.SwingUtilities;

/** The single live JVM session: attaches the bundled Java agent, and holds and detaches the session. */
public final class LiveAttachService
{

    private static final LiveAttachService INSTANCE = new LiveAttachService();

    /** The JVM that is attached and its project, or null. */
    @Getter
    private volatile LiveProject live;
    /** Whether the attached JVM was started by Run. */
    @Getter
    private boolean runSession;
    private Runnable onConnectionLost;

    private LiveAttachService()
    {
    }

    /** @return the single instance */
    public static LiveAttachService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Tells whether a session is attached.
     *
     * @return true while a session is held
     */
    public boolean isAttached()
    {
        return live != null;
    }

    /**
     * Sets what runs on the EDT when the held session's connection drops, typically a full detach; it is not run for a session already detached or replaced.
     *
     * @param onConnectionLost the action, or null for none
     */
    public void setOnConnectionLost(Runnable onConnectionLost)
    {
        this.onConnectionLost = onConnectionLost;
    }

    /**
     * Takes over the connection to a process launched by Run and turns the live features on; call on the event thread.
     *
     * @param adopted the connection and the project that runs
     */
    public void adoptRunSession(LiveProject adopted)
    {
        adopt(adopted, true);
    }

    /**
     * Takes over the connection to a process the user chose and turns the live features on; call on the event thread.
     *
     * @param adopted the connection and the project read through it
     */
    public void adopt(LiveProject adopted)
    {
        adopt(adopted, false);
    }

    private void adopt(LiveProject adopted, boolean launchedByRun)
    {
        detach();
        live = adopted;
        runSession = launchedByRun;
        watch(adopted);
        EventBus.getInstance().post(new LiveSessionEvent(this, true));
    }

    private void watch(LiveProject watched)
    {
        watched.getSession().addEventListener(event ->
        {
            if (event.getKind() == LiveEvent.Kind.VM_DEATH)
            {
                SwingUtilities.invokeLater(() ->
                {
                    if (live == watched && onConnectionLost != null)
                    {
                        onConnectionLost.run();
                    }
                });
            }
        });
    }

    /**
     * Writes the bundled agent to a file named after its content, so that a JVM still holding another version's file is no obstacle.
     *
     * @return the agent jar
     * @throws IOException if JStudio was built without the agent or the file cannot be written
     */
    public File resolveAgentJar() throws IOException
    {
        byte[] agent;
        try (InputStream in = LiveAttachService.class.getResourceAsStream("/agent/live-agent.bin"))
        {
            if (in == null)
            {
                throw new FileNotFoundException("this build of JStudio has no live agent");
            }
            agent = in.readAllBytes();
        }
        Path folder = Path.of(System.getProperty("java.io.tmpdir"), "jstudio-live");
        Path jar = folder.resolve("live-agent-" + UUID.nameUUIDFromBytes(agent) + ".jar");
        if (!Files.exists(jar))
        {
            Files.createDirectories(folder);
            SafeFiles.write(jar, out -> out.write(agent));
        }
        return jar.toFile();
    }

    /**
     * Attaches the agent to a JVM without holding the session or changing anything else, which may take a while.
     *
     * @param pid the target process id
     * @return the connected session
     * @throws Exception if attaching fails
     */
    public LiveSession connect(String pid) throws Exception
    {
        return LiveSession.attach(pid, resolveAgentJar().getAbsolutePath());
    }

    /** Closes the session and turns the live features off; safe to call when nothing is attached. */
    public void detach()
    {
        LiveProject ended = live;
        if (ended != null)
        {
            live = null;
            runSession = false;
            ended.getSession().close();
            EventBus.getInstance().post(new LiveSessionEvent(this, false));
        }
    }
}
