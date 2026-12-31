package com.tonic.service.history;

import com.tonic.model.Snapshot;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The names of the classes and resources that a snapshot and the current project do not have in common. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class HistoryDifference
{

    /** The internal names of classes that changed, were added or were removed since the snapshot, sorted. */
    private final Set<String> classes;

    /** The paths of resources that changed, were added or were removed since the snapshot, sorted. */
    private final Set<String> resources;

    static HistoryDifference between(Snapshot snapshot, Map<String, String> classHashes, Map<String, String> resourceHashes)
    {
        return new HistoryDifference(differing(snapshot.getClasses(), classHashes), differing(snapshot.getResources(), resourceHashes));
    }

    private static Set<String> differing(Map<String, String> before, Map<String, String> now)
    {
        Set<String> names = new TreeSet<>(before.keySet());
        names.addAll(now.keySet());
        names.removeIf(name -> before.containsKey(name) && before.get(name).equals(now.get(name)));
        return names;
    }

    /**
     * Reports whether there is no difference.
     *
     * @return true when the project is as it was in the snapshot
     */
    public boolean isEmpty()
    {
        return classes.isEmpty() && resources.isEmpty();
    }
}
