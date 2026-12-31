package com.tonic.service.recording;

import com.tonic.model.MemberName;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A method in a call tree, with what was measured in it and in all it called. */
public final class CallTreeNode
{

    /** The method, or null for the root of the tree. */
    @Getter
    private final MemberName method;
    private final Map<MemberName, CallTreeNode> children = new LinkedHashMap<>();
    @Getter
    private long totalWeight;
    @Getter
    private long selfWeight;

    CallTreeNode(MemberName method)
    {
        this.method = method;
    }

    void add(List<MemberName> calls, long weight)
    {
        CallTreeNode node = this;
        node.totalWeight += weight;
        for (MemberName call : calls)
        {
            node = node.children.computeIfAbsent(call, CallTreeNode::new);
            node.totalWeight += weight;
        }
        node.selfWeight += weight;
    }

    /**
     * Returns the methods this one called.
     *
     * @return a new list, those with the most weight first
     */
    public List<CallTreeNode> sortedChildren()
    {
        List<CallTreeNode> sorted = new ArrayList<>(children.values());
        sorted.sort(Comparator.comparingLong(CallTreeNode::getTotalWeight).reversed());
        return sorted;
    }
}
