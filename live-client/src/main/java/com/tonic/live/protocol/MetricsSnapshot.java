package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

/** The runtime metrics of a target JVM at one moment; counters count from its start, sizes are in bytes, and a size, limit or CPU load the JVM does not tell is -1. */
@Getter
@Builder
public final class MetricsSnapshot
{
    private final long uptimeMs;
    private final long heapUsed;
    private final long heapCommitted;
    private final long heapMax;
    private final long nonHeapUsed;
    private final long nonHeapMax;
    /** The CPU load of the process, from 0 to 1. */
    private final double processCpuLoad;
    /** The CPU load of the whole computer, from 0 to 1. */
    private final double systemCpuLoad;
    private final int availableProcessors;
    private final int threadCount;
    private final int daemonThreadCount;
    private final int peakThreadCount;
    private final int loadedClassCount;
    private final long totalLoadedClassCount;
    private final long unloadedClassCount;
    private final List<MemoryPool> memoryPools;
    private final List<GcStat> gcStats;

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i64(uptimeMs).i64(heapUsed).i64(heapCommitted).i64(heapMax).i64(nonHeapUsed).i64(nonHeapMax);
        to.f64(processCpuLoad).f64(systemCpuLoad).i32(availableProcessors);
        to.i32(threadCount).i32(daemonThreadCount).i32(peakThreadCount);
        to.i32(loadedClassCount).i64(totalLoadedClassCount).i64(unloadedClassCount);
        to.list(memoryPools, MemoryPool::write).list(gcStats, GcStat::write);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static MetricsSnapshot read(WireReader from) throws IOException
    {
        return new MetricsSnapshot(from.i64(), from.i64(), from.i64(), from.i64(), from.i64(), from.i64(), from.f64(), from.f64(), from.i32(), from.i32(), from.i32(), from.i32(), from.i32(), from.i64(), from.i64(), from.list(MemoryPool::read), from.list(GcStat::read));
    }

    /** A memory pool's usage, such as Metaspace, an Eden space, or the code cache. */
    @Getter
    public static final class MemoryPool
    {
        private final String name;
        private final long used;
        private final long committed;
        private final long max;

        /**
         * Creates a pool entry.
         *
         * @param name the pool name
         * @param used the bytes in use
         * @param committed the bytes committed
         * @param max the limit in bytes
         */
        public MemoryPool(String name, long used, long committed, long max)
        {
            this.name = name;
            this.used = used;
            this.committed = committed;
            this.max = max;
        }

        private void write(WireWriter to)
        {
            to.string(name).i64(used).i64(committed).i64(max);
        }

        private static MemoryPool read(WireReader from) throws IOException
        {
            return new MemoryPool(from.string(), from.i64(), from.i64(), from.i64());
        }
    }

    /** How often a garbage collector ran and how long it took in all. */
    @Getter
    public static final class GcStat
    {
        private final String name;
        private final long collectionCount;
        private final long collectionTimeMs;

        /**
         * Creates a collector entry.
         *
         * @param name the collector name
         * @param collectionCount the collections so far
         * @param collectionTimeMs the time they took, in milliseconds
         */
        public GcStat(String name, long collectionCount, long collectionTimeMs)
        {
            this.name = name;
            this.collectionCount = collectionCount;
            this.collectionTimeMs = collectionTimeMs;
        }

        private void write(WireWriter to)
        {
            to.string(name).i64(collectionCount).i64(collectionTimeMs);
        }

        private static GcStat read(WireReader from) throws IOException
        {
            return new GcStat(from.string(), from.i64(), from.i64());
        }
    }
}
