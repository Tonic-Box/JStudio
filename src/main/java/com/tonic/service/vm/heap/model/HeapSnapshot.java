package com.tonic.service.vm.heap.model;

import java.util.Map;
import lombok.Getter;

/** How many objects of each class a run allocated, kept under a name to compare later runs with. */
@Getter
public final class HeapSnapshot
{

    private final String label;
    private final Map<String, Integer> classCounts;

    /**
     * Creates a snapshot.
     *
     * @param label the name
     * @param classCounts the number of objects by class, copied
     */
    public HeapSnapshot(String label, Map<String, Integer> classCounts)
    {
        this.label = label;
        this.classCounts = Map.copyOf(classCounts);
    }

    /** @return the number of objects of all classes */
    public int getObjectCount()
    {
        return classCounts.values().stream().mapToInt(Integer::intValue).sum();
    }
}
