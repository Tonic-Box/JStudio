package com.tonic.service.recording;

import com.tonic.model.MemberName;
import lombok.Getter;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** What events of one sort add up to, by where in the program they happened and by what they were about. */
public final class Profile
{

    @Getter
    private final CallTreeNode tree = new CallTreeNode(null);
    private final Map<String, Tally> tallies = new LinkedHashMap<>();

    void add(String about, List<MemberName> calls, long weight)
    {
        tree.add(calls, weight);
        tallies.computeIfAbsent(about, Tally::new).add(weight);
    }

    /**
     * Returns the weight of all events.
     *
     * @return the bytes, nanoseconds or number of them
     */
    public long getWeight()
    {
        return tree.getTotalWeight();
    }

    /**
     * Reports whether no such event was recorded.
     *
     * @return true when there was none
     */
    public boolean isEmpty()
    {
        return tallies.isEmpty();
    }

    /**
     * Returns the events by what they were about.
     *
     * @return a new list, those with the most weight first
     */
    public List<Tally> getTallies()
    {
        return tallies.values().stream().sorted(Comparator.comparingLong(Tally::getWeight).reversed()).collect(Collectors.toList());
    }
}
