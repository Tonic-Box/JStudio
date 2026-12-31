package com.tonic.live.agent;

import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import jdk.jfr.Configuration;
import jdk.jfr.EventSettings;
import jdk.jfr.EventType;
import jdk.jfr.FlightRecorder;
import jdk.jfr.Recording;

/** The one Flight Recorder recording a connection can have. */
final class Recorder
{

    private static final Map<Integer, Set<String>> EVENTS = Map.of(LiveProtocol.JFR_CAT_CPU, Set.of("jdk.ExecutionSample", "jdk.NativeMethodSample"), LiveProtocol.JFR_CAT_ALLOC, Set.of("jdk.ObjectAllocationInNewTLAB", "jdk.ObjectAllocationOutsideTLAB"), LiveProtocol.JFR_CAT_LOCKS, Set.of("jdk.JavaMonitorEnter", "jdk.JavaMonitorWait", "jdk.ThreadPark"), LiveProtocol.JFR_CAT_EXCEPTIONS, Set.of("jdk.JavaExceptionThrow", "jdk.JavaErrorThrow"));
    /** Recorded by default since Java 16. It misses most of what a busy program allocates, so the events above are used instead. */
    private static final String ALLOCATION_SAMPLE = "jdk.ObjectAllocationSample";
    private static final Duration SHORTEST_WAIT = Duration.ofMillis(10);

    private Recording recording;

    static boolean isAvailable()
    {
        return FlightRecorder.isAvailable();
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_JFR_START, this::start);
        handlers.put(LiveProtocol.MSG_JFR_STOP, (request, reply) -> reply.string(stop()));
        handlers.put(LiveProtocol.MSG_JFR_SNAPSHOT, (request, reply) -> reply.string(write(running())));
    }

    void close()
    {
        if (recording != null)
        {
            recording.close();
            recording = null;
        }
    }

    private void start(WireReader request, WireWriter reply) throws Exception
    {
        if (recording != null)
        {
            throw new RequestException("A recording is already running");
        }
        Recording started = new Recording(Configuration.getConfiguration(request.string()));
        started.setName("JStudio");
        started.setToDisk(true);
        int categories = request.i32();
        long megabytes = request.i32();
        if (megabytes > 0)
        {
            started.setMaxSize(megabytes << 20);
        }
        Set<String> known = FlightRecorder.getFlightRecorder().getEventTypes().stream().map(EventType::getName).collect(Collectors.toSet());
        EVENTS.forEach((category, events) -> events.stream().filter(known::contains).forEach(event -> choose(started, event, category, (categories & category) != 0)));
        if (known.contains(ALLOCATION_SAMPLE))
        {
            started.disable(ALLOCATION_SAMPLE);
        }
        started.start();
        recording = started;
    }

    private static void choose(Recording recording, String event, int category, boolean wanted)
    {
        if (!wanted)
        {
            recording.disable(event);
            return;
        }
        EventSettings settings = recording.enable(event).withStackTrace();
        if (category == LiveProtocol.JFR_CAT_LOCKS)
        {
            settings.withThreshold(SHORTEST_WAIT);
        }
    }

    private Recording running() throws RequestException
    {
        if (recording == null)
        {
            throw new RequestException("No recording is running");
        }
        return recording;
    }

    private String stop() throws IOException, RequestException
    {
        try (Recording ended = running())
        {
            recording = null;
            ended.stop();
            return write(ended);
        }
    }

    private static String write(Recording recording) throws IOException
    {
        Path file = RuntimeInfo.newFile(".jfr");
        recording.dump(file);
        return file.toString();
    }
}
