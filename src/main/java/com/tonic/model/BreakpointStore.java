package com.tonic.model;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

/** The breakpoints of a project, in the order they were set. */
public final class BreakpointStore
{
    private final Map<CodePlace, Breakpoint> breakpoints = new LinkedHashMap<>();

    /**
     * Lists the breakpoints.
     *
     * @return a copy of the list
     */
    public synchronized List<Breakpoint> getAll()
    {
        return List.copyOf(breakpoints.values());
    }

    /**
     * Finds the breakpoint at an instruction.
     *
     * @param place the instruction
     * @return its breakpoint, or null when there is none
     */
    public synchronized Breakpoint get(CodePlace place)
    {
        return breakpoints.get(place);
    }

    /**
     * Sets a breakpoint, which replaces the one at the same instruction.
     *
     * @param breakpoint the breakpoint
     */
    public synchronized void put(Breakpoint breakpoint)
    {
        breakpoints.put(breakpoint.getPlace(), breakpoint);
    }

    /**
     * Removes the breakpoint at an instruction.
     *
     * @param place the instruction
     */
    public synchronized void remove(CodePlace place)
    {
        breakpoints.remove(place);
    }

    /**
     * Replaces every breakpoint.
     *
     * @param all the breakpoints to hold
     */
    public synchronized void setAll(Collection<Breakpoint> all)
    {
        breakpoints.clear();
        all.forEach(this::put);
    }

    /**
     * Moves the breakpoints with the code they are in.
     *
     * @param move gives the present place of an instruction, or null when it is gone
     * @return true if a breakpoint moved or went away
     */
    public synchronized boolean move(UnaryOperator<CodePlace> move)
    {
        List<Breakpoint> before = getAll();
        List<Breakpoint> after = before.stream().filter(breakpoint -> move.apply(breakpoint.getPlace()) != null).map(breakpoint -> new Breakpoint(move.apply(breakpoint.getPlace()), breakpoint.isEnabled())).collect(Collectors.toList());
        setAll(after);
        return !after.equals(before);
    }
}
