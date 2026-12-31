package com.tonic.service.recording;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.model.Renames;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;
import jdk.jfr.Recording;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("a recording tells what the program did")
class JfrRecordingTest
{

    private static final int MEGABYTES = 100;

    private static volatile Object sink;

    private static final class Odd extends Error
    {
    }

    @Test
    @DisplayName("allocated bytes, thrown errors and idle waiting are not mixed up or counted twice")
    void numbersMatch(@TempDir Path folder) throws Exception
    {
        Path file = folder.resolve("test.jfr");
        ReentrantLock lock = new ReentrantLock();
        Condition never = lock.newCondition();
        try (Recording recording = new Recording())
        {
            for (String event : List.of("jdk.ObjectAllocationInNewTLAB", "jdk.ObjectAllocationOutsideTLAB", "jdk.JavaExceptionThrow", "jdk.JavaErrorThrow", "jdk.ThreadPark"))
            {
                recording.enable(event).withStackTrace();
            }
            recording.start();
            for (int i = 0; i < MEGABYTES * 1024; i++)
            {
                sink = new byte[1008];
            }
            for (int i = 0; i < 30; i++)
            {
                sink = new Odd();
            }
            lock.lock();
            assertFalse(never.await(100, TimeUnit.MILLISECONDS));
            lock.unlock();
            recording.stop();
            recording.dump(file);
        }

        String name = Odd.class.getName().replace('.', '/');
        JfrRecording read = JfrRecording.read(file.toFile(), new Renames(Map.of(name, "a/Renamed"), Map.of()));

        long bytes = read.getAllocations().getTallies().stream().filter(tally -> tally.getName().equals("byte[]")).mapToLong(Tally::getWeight).sum();
        assertEquals(MEGABYTES, bytes / 1_048_576.0, MEGABYTES * 0.2);
        assertEquals(List.of(30L), read.getThrowables().stream().filter(tally -> tally.getName().equals("a.Renamed")).map(Tally::getCount).collect(Collectors.toList()));
        assertTrue(read.getWaiting().getTallies().stream().anyMatch(tally -> tally.getName().endsWith("ConditionObject") && tally.getWeight() >= 90_000_000), "the wait is listed");
        assertTrue(read.getContention().getTallies().stream().noneMatch(tally -> tally.getName().endsWith("ConditionObject")), "and not as a lock");
    }
}
