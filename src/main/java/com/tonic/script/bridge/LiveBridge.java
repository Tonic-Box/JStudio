package com.tonic.script.bridge;

import com.tonic.live.Deadlocks;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.model.ClassEntryModel;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.service.live.LiveProject;
import com.tonic.util.Failures;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Lets scripts work with the program JStudio is attached to. */
public final class LiveBridge extends AbstractBridge
{

    private final LiveProject live;
    private final LiveSession session;

    /**
     * Creates the bridge.
     *
     * @param live the attached program
     */
    public LiveBridge(LiveProject live)
    {
        super("live");
        this.live = live;
        this.session = live.getSession();
    }

    /** Something asked of the program, which may be gone. */
    @FunctionalInterface
    private interface Request<T>
    {

        T send() throws IOException;
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("threads", () -> ask(() -> session.getThreadStacks(0)).stream().map(LiveBridge::wrap).collect(Collectors.toList()));
        object.function("deadlocks", () -> Deadlocks.find(ask(session::getContention)).stream().map(ring -> ring.stream().map(String::valueOf).collect(Collectors.toList())).collect(Collectors.toList()));
        object.function("captureLoads", capture -> ask(() ->
        {
            session.setCaptureLoads(capture.asBoolean());
            return true;
        }));
        object.function("redefineFromProject", this::redefine);
    }

    private static <T> T ask(Request<T> request)
    {
        try
        {
            return request.send();
        }
        catch (IOException e)
        {
            throw new ScriptException("The attached program did not do it: " + Failures.describe(e));
        }
    }

    private static ScriptObject wrap(ThreadStack thread)
    {
        return new ScriptObject().value("id", thread.getId()).value("name", thread.getName()).value("state", thread.getStateEnum().name());
    }

    private boolean redefine(ScriptValue type)
    {
        ClassEntryModel picked = type.asJava(ClassEntryModel.class);
        ClassEntryModel entry = picked != null ? picked : live.getProject().findClassByName(type.asString());
        if (entry == null)
        {
            throw new ScriptException("There is no class " + type.asString());
        }
        ask(() -> live.redefine(List.of(entry.getClassFile()), Map.of()));
        return true;
    }
}
