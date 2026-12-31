package com.tonic.ui.core.component;

import com.tonic.util.Parallel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** A search under way: how far it is and what it has found. Its work may add results from several threads. */
public final class SearchRun<T>
{

    private final int limit;
    private final AtomicInteger read = new AtomicInteger();
    private final AtomicInteger unreadable = new AtomicInteger();
    private final AtomicInteger found = new AtomicInteger();
    private final Queue<T> results = new ConcurrentLinkedQueue<>();
    /** The results that are not shown yet. */
    private final Queue<T> arrivals = new ConcurrentLinkedQueue<>();
    private volatile boolean stopped;

    SearchRun(int limit)
    {
        this.limit = limit;
    }

    /**
     * Searches items, several at once. One that cannot be read is counted and left out.
     *
     * @param <I> the type of the items
     * @param items the items
     * @param work searches one item
     */
    public <I> void forEach(Collection<I> items, Consumer<I> work)
    {
        forEachIn(items.stream().map(List::of).collect(Collectors.toList()), work);
    }

    /**
     * Searches items in groups, several groups at once but each group in order. An item that cannot be read is counted and left out.
     *
     * @param <I> the type of the items
     * @param groups the groups
     * @param work searches one item
     */
    public <I> void forEachIn(Collection<List<I>> groups, Consumer<I> work)
    {
        Parallel.forEach(groups, this::isStopped, group -> group.forEach(item -> search(item, work)));
    }

    private <I> void search(I item, Consumer<I> work)
    {
        if (isStopped())
        {
            throw new CancellationException();
        }
        try
        {
            work.accept(item);
        }
        catch (CancellationException e)
        {
            throw e;
        }
        catch (RuntimeException | StackOverflowError e)
        {
            unreadable.incrementAndGet();
        }
        read.incrementAndGet();
    }

    /**
     * Adds a result, unless there are as many as wanted already.
     *
     * @param result the result
     */
    public void add(T result)
    {
        if (found.incrementAndGet() <= limit)
        {
            results.add(result);
            arrivals.add(result);
        }
    }

    /**
     * Tells whether nothing more is wanted, in which case the work should end.
     *
     * @return true once the search was stopped or found more than it may show
     */
    public boolean isStopped()
    {
        return stopped || isFull();
    }

    boolean isFull()
    {
        return found.get() > limit;
    }

    void stop()
    {
        stopped = true;
    }

    int getRead()
    {
        return read.get();
    }

    int getUnreadable()
    {
        return unreadable.get();
    }

    List<T> takeArrivals()
    {
        List<T> arrived = new ArrayList<>();
        for (T result = arrivals.poll(); result != null; result = arrivals.poll())
        {
            arrived.add(result);
        }
        return arrived;
    }

    List<T> complete(Work<T> work, Comparator<T> order) throws Exception
    {
        try
        {
            work.run(this);
        }
        catch (CancellationException e)
        {
            if (!isFull())
            {
                throw e;
            }
        }
        List<T> sorted = new ArrayList<>(results);
        sorted.sort(order);
        return sorted;
    }

    /** The work of a search. */
    @FunctionalInterface
    public interface Work<T>
    {
        /**
         * Goes through what is searched, off the event thread.
         *
         * @param run counts the items and receives the results
         * @throws Exception if the search fails
         */
        void run(SearchRun<T> run) throws Exception;
    }
}
