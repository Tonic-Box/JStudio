package com.tonic.live.agent;

import com.tonic.live.protocol.CallEnd;
import com.tonic.live.protocol.CallStart;
import com.tonic.live.protocol.TracedCalls;
import java.lang.reflect.Field;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Notes the calls that traced code reports and passes them on several times a second. The target's own threads run what is called from there, so that part waits for nothing, runs none of the target's code and lets no failure out. */
final class CallRecorder
{
    private static final int MILLIS_BETWEEN_REPORTS = 100;
    /** Calls that are not passed on yet, as when the connection is slow. More are left out. */
    private static final int MOST_WAITING = 50_000;
    private static final int MOST_IN_SECOND = 20_000;
    private static final AtomicLong NUMBERS = new AtomicLong();
    private static final Field MESSAGE = messageField();

    private final Consumer<TracedCalls> reports;
    private final Queue<CallStart> starts = new ConcurrentLinkedQueue<>();
    private final Queue<CallEnd> ends = new ConcurrentLinkedQueue<>();
    private final AtomicInteger waiting = new AtomicInteger();
    private final AtomicInteger leftOut = new AtomicInteger();
    private final Quota all = new Quota();
    private final Map<List<String>, Quota> methods = new ConcurrentHashMap<>();
    private final ThreadLocal<Deque<OpenCall>> openCalls = ThreadLocal.withInitial(ArrayDeque::new);
    private final ScheduledExecutorService sender = Executors.newSingleThreadScheduledExecutor(task -> AgentConnection.thread(task, "-trace"));
    /** Passes on what is left when the program ends. */
    private final Thread lastReport = AgentConnection.thread(this::report, "-last-trace");
    private volatile int mostInSecond;

    CallRecorder(Consumer<TracedCalls> reports)
    {
        this.reports = reports;
        Runtime.getRuntime().addShutdownHook(lastReport);
        sender.scheduleWithFixedDelay(this::report, MILLIS_BETWEEN_REPORTS, MILLIS_BETWEEN_REPORTS, TimeUnit.MILLISECONDS);
    }

    private static Field messageField()
    {
        try
        {
            Field field = Throwable.class.getDeclaredField("detailMessage");
            return field.trySetAccessible() ? field : null;
        }
        catch (NoSuchFieldException e)
        {
            return null;
        }
    }

    /** Sets how many calls of each method are passed on in a second, so that one that is called all the time leaves room for the others. */
    void setMostInSecond(int most)
    {
        mostInSecond = most;
    }

    void started(String className, String method, String descriptor, Object[] arguments)
    {
        try
        {
            Deque<OpenCall> open = openCalls.get();
            boolean isReported = hasRoom(methods.computeIfAbsent(List.of(className, method, descriptor), key -> new Quota()));
            OpenCall call = new OpenCall(className, method, descriptor, isReported ? NUMBERS.incrementAndGet() : 0);
            if (isReported)
            {
                List<String> values = Stream.of(arguments).map(Values::label).collect(Collectors.toList());
                starts.add(CallStart.builder().number(call.number).time(System.currentTimeMillis()).depth(open.size()).thread(Thread.currentThread().getName()).className(className).methodName(method).descriptor(descriptor).arguments(values).build());
            }
            open.push(call);
        }
        catch (Throwable e)
        {
            leftOut.incrementAndGet();
        }
    }

    private boolean hasRoom(Quota ofMethod)
    {
        long now = TimeUnit.NANOSECONDS.toSeconds(System.nanoTime());
        if (!ofMethod.take(now, mostInSecond) || !all.take(now, MOST_IN_SECOND) || waiting.get() >= MOST_WAITING)
        {
            leftOut.incrementAndGet();
            return false;
        }
        waiting.incrementAndGet();
        return true;
    }

    void returned(String className, String method, String descriptor, Object result)
    {
        long now = System.nanoTime();
        try
        {
            OpenCall call = close(className, method, descriptor);
            if (call != null)
            {
                ends.add(new CallEnd(call.number, now - call.start, "", Values.label(result)));
            }
        }
        catch (Throwable e)
        {
            leftOut.incrementAndGet();
        }
    }

    void threw(String className, String method, String descriptor, Throwable thrown)
    {
        long now = System.nanoTime();
        try
        {
            OpenCall call = close(className, method, descriptor);
            if (call != null)
            {
                Object message = MESSAGE == null ? null : MESSAGE.get(thrown);
                ends.add(new CallEnd(call.number, now - call.start, thrown.getClass().getName(), message == null ? "" : Values.label(message)));
            }
        }
        catch (Throwable e)
        {
            leftOut.incrementAndGet();
        }
    }

    /** Finds the call that ends, or null when it was not reported. Calls above it have ended without a word, as constructors that fail early do. */
    private OpenCall close(String className, String method, String descriptor)
    {
        Deque<OpenCall> open = openCalls.get();
        while (!open.isEmpty())
        {
            OpenCall call = open.pop();
            if (call.method.equals(method) && call.descriptor.equals(descriptor) && call.className.equals(className))
            {
                return call.number == 0 ? null : call;
            }
        }
        return null;
    }

    private synchronized void report()
    {
        List<CallEnd> ended = takeAll(ends);
        List<CallStart> started = takeAll(starts);
        waiting.addAndGet(-started.size());
        int missed = leftOut.getAndSet(0);
        if (missed > 0 || !started.isEmpty() || !ended.isEmpty())
        {
            reports.accept(new TracedCalls(started, ended, missed));
        }
    }

    private static <T> List<T> takeAll(Queue<T> queue)
    {
        List<T> taken = new ArrayList<>();
        for (T next = queue.poll(); next != null; next = queue.poll())
        {
            taken.add(next);
        }
        return taken;
    }

    /** Passes on what is left and ends. */
    void close()
    {
        try
        {
            Runtime.getRuntime().removeShutdownHook(lastReport);
        }
        catch (IllegalStateException e)
        {
            return;
        }
        sender.execute(this::report);
        sender.shutdown();
    }

    /** A call that has not ended. */
    private static final class OpenCall
    {
        private final String className;
        private final String method;
        private final String descriptor;
        private final long number;
        private final long start = System.nanoTime();

        /** Notes a call; its number is 0 when it is not reported. */
        private OpenCall(String className, String method, String descriptor, long number)
        {
            this.className = className;
            this.method = method;
            this.descriptor = descriptor;
            this.number = number;
        }
    }
}
