package com.tonic.service.vm.heap.model;

import com.tonic.util.DescriptorParser;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** An object a run allocated: when, where and what was written to it since. */
@Getter
@RequiredArgsConstructor
public final class HeapObject
{

    private final ObjectInstance instance;
    private final long allocationTime;
    private final HeapLocation location;
    private final List<HeapWrite> writes = new ArrayList<>();

    /** @return the identity hash code the program sees */
    public int getId()
    {
        return instance.getIdentityHashCode();
    }

    /** @return the internal name of the class, such as java/lang/String or [I */
    public String getClassName()
    {
        return instance.getClassName();
    }

    /**
     * Shortens a class name for display.
     *
     * @param className the internal name of a class or array type
     * @return the name without its package, such as String or int[]
     */
    public static String simpleName(String className)
    {
        return className.startsWith("[") ? DescriptorParser.formatFieldDescriptor(className) : DescriptorParser.extractSimpleName(className);
    }
}
