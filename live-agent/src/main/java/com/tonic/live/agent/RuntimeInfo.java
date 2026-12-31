package com.tonic.live.agent;

import com.tonic.live.protocol.ContentionEdge;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.MetricsSnapshot;
import com.tonic.live.protocol.StackFrame;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import com.tonic.live.value.TypeNames;
import java.io.IOException;
import java.lang.management.ClassLoadingMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.MemoryUsage;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Tells how the target's JVM is doing: its threads, memory and load. */
final class RuntimeInfo
{

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_GET_CONTENTION, (request, reply) -> readContention(reply));
        handlers.put(LiveProtocol.MSG_GET_THREAD_STACKS, this::readStacks);
        handlers.put(LiveProtocol.MSG_GET_METRICS, (request, reply) -> readMetrics().write(reply));
    }

    static boolean hasFlightRecorder()
    {
        return ModuleLayer.boot().findModule("jdk.jfr").isPresent() && Recorder.isAvailable();
    }

    /** Names a file that does not exist yet, for JStudio to read and delete. */
    static Path newFile(String extension)
    {
        return Path.of(System.getProperty("java.io.tmpdir"), "jstudio-" + UUID.randomUUID() + extension).toAbsolutePath();
    }

    private static Stream<ThreadInfo> threads(int maxFrames)
    {
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        return Arrays.stream(threads.getThreadInfo(threads.getAllThreadIds(), maxFrames)).filter(Objects::nonNull);
    }

    private static void readContention(WireWriter reply)
    {
        reply.list(threads(0).filter(thread -> thread.getLockOwnerId() >= 0).map(thread -> new ContentionEdge(thread.getThreadId(), thread.getThreadName(), thread.getLockInfo().getClassName().replace('.', '/'), thread.getLockOwnerId(), Objects.requireNonNullElse(thread.getLockOwnerName(), ""))).collect(Collectors.toList()), ContentionEdge::write);
    }

    private void readStacks(WireReader request, WireWriter reply) throws IOException
    {
        int maxFrames = Math.max(0, request.i32());
        reply.list(threads(maxFrames).map(thread -> new ThreadStack(thread.getThreadId(), thread.getThreadName(), thread.getThreadState().ordinal(), frames(thread))).collect(Collectors.toList()), ThreadStack::write);
    }

    private static List<StackFrame> frames(ThreadInfo thread)
    {
        return Arrays.stream(thread.getStackTrace()).map(frame -> new StackFrame(TypeNames.internal(frame.getClassName()), frame.getMethodName(), Objects.requireNonNullElse(frame.getFileName(), ""), frame.getLineNumber())).collect(Collectors.toList());
    }

    private static MetricsSnapshot readMetrics()
    {
        MemoryMXBean memory = ManagementFactory.getMemoryMXBean();
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        ClassLoadingMXBean classes = ManagementFactory.getClassLoadingMXBean();
        OperatingSystemMXBean system = ManagementFactory.getOperatingSystemMXBean();
        MemoryUsage heap = memory.getHeapMemoryUsage();
        MemoryUsage nonHeap = memory.getNonHeapMemoryUsage();
        boolean tellsLoad = ModuleLayer.boot().findModule("jdk.management").isPresent() && system instanceof com.sun.management.OperatingSystemMXBean;
        return MetricsSnapshot.builder().uptimeMs(ManagementFactory.getRuntimeMXBean().getUptime())
                .heapUsed(heap.getUsed()).heapCommitted(heap.getCommitted()).heapMax(heap.getMax())
                .nonHeapUsed(nonHeap.getUsed()).nonHeapMax(nonHeap.getMax())
                .processCpuLoad(tellsLoad ? ((com.sun.management.OperatingSystemMXBean) system).getProcessCpuLoad() : -1)
                .systemCpuLoad(tellsLoad ? ((com.sun.management.OperatingSystemMXBean) system).getSystemCpuLoad() : -1)
                .availableProcessors(system.getAvailableProcessors())
                .threadCount(threads.getThreadCount()).daemonThreadCount(threads.getDaemonThreadCount()).peakThreadCount(threads.getPeakThreadCount())
                .loadedClassCount(classes.getLoadedClassCount()).totalLoadedClassCount(classes.getTotalLoadedClassCount()).unloadedClassCount(classes.getUnloadedClassCount())
                .memoryPools(ManagementFactory.getMemoryPoolMXBeans().stream().filter(pool -> pool.getUsage() != null).map(pool -> new MetricsSnapshot.MemoryPool(pool.getName(), pool.getUsage().getUsed(), pool.getUsage().getCommitted(), pool.getUsage().getMax())).collect(Collectors.toList()))
                .gcStats(ManagementFactory.getGarbageCollectorMXBeans().stream().map(collector -> new MetricsSnapshot.GcStat(collector.getName(), collector.getCollectionCount(), collector.getCollectionTime())).collect(Collectors.toList()))
                .build();
    }
}
