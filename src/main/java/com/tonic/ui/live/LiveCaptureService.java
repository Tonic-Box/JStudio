package com.tonic.ui.live;

import com.tonic.live.protocol.LiveEvent;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.util.Failures;
import java.io.IOException;
import java.util.function.Consumer;
import lombok.Getter;

/** Adds the classes the target loads from now on to the project, so that generated classes that never were in a file show up; use it on the event thread. */
public final class LiveCaptureService
{

    private final LiveProject live;
    private final Consumer<LiveEvent> hook = this::onEvent;
    @Getter
    private boolean armed;

    /**
     * Creates a disarmed capture service.
     *
     * @param live the JVM whose class loads are captured and the project they are added to
     */
    public LiveCaptureService(LiveProject live)
    {
        this.live = live;
        live.getSession().addEventListener(hook);
    }

    /**
     * Turns the capture on or off without waiting for the target.
     *
     * @param on whether to capture class loads
     */
    public void setArmed(boolean on)
    {
        if (armed == on)
        {
            return;
        }
        armed = on;
        SwingWorkers.run(() ->
        {
            live.getSession().setCaptureLoads(on);
            return on;
        }, done ->
        {
        }, failure -> failed(on, failure));
    }

    private void failed(boolean on, Throwable failure)
    {
        armed = !on;
        if (!live.getSession().isOpen())
        {
            return;
        }
        ConsoleLogService.getInstance().error("Capturing class loads could not be turned " + (on ? "on" : "off") + ": " + Failures.describe(failure));
    }

    /** Stops listening, for a session that ends. */
    public void dispose()
    {
        live.getSession().removeEventListener(hook);
    }

    private void onEvent(LiveEvent event)
    {
        if (event.getKind() != LiveEvent.Kind.CLASS_LOADED)
        {
            return;
        }
        try
        {
            live.addCaptured(event.getClassBytes()).ifPresent(name -> ConsoleLogService.getInstance().info("The target loaded " + name.replace('/', '.')));
        }
        catch (IOException | RuntimeException e)
        {
            ConsoleLogService.getInstance().error("A class the target loaded could not be added", e);
        }
    }
}
