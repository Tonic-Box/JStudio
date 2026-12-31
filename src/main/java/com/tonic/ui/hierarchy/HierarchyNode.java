package com.tonic.ui.hierarchy;

import com.tonic.model.Symbol;
import lombok.AccessLevel;
import lombok.Getter;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;

/** A class or method in a hierarchy, or a heading over some. What is below it is read when it is first asked for. */
@Getter(AccessLevel.PACKAGE)
final class HierarchyNode
{

    private final String text;

    /** What the node stands for, or null for a heading. */
    private final Symbol symbol;

    private final String iconName;

    /** Whether it can be opened, which only what is in the project can. */
    private final boolean inProject;

    @Getter(AccessLevel.NONE)
    private final Supplier<List<HierarchyNode>> below;

    @Getter(AccessLevel.NONE)
    private List<HierarchyNode> children;

    /**
     * Creates a class or method.
     *
     * @param text what is shown
     * @param symbol the class or method
     * @param iconName the name of its icon
     * @param inProject whether the project has it
     * @param below reads what is below it
     */
    HierarchyNode(String text, Symbol symbol, String iconName, boolean inProject, Supplier<List<HierarchyNode>> below)
    {
        this.text = text;
        this.symbol = symbol;
        this.iconName = iconName;
        this.inProject = inProject;
        this.below = below;
    }

    /**
     * Creates a heading.
     *
     * @param text what is shown
     * @param children what is under it
     */
    HierarchyNode(String text, List<HierarchyNode> children)
    {
        this(text, null, null, true, () -> children);
    }

    synchronized List<HierarchyNode> getChildren()
    {
        if (children == null)
        {
            children = below.get();
        }
        return children;
    }

    /** @return whether what is below it has been read */
    synchronized boolean isRead()
    {
        return children != null;
    }

    /**
     * Reads the nodes below this one, the upper ones first.
     *
     * @param most how many to read
     */
    void readAhead(int most)
    {
        Deque<HierarchyNode> pending = new ArrayDeque<>(getChildren());
        for (int read = pending.size(); read < most && !pending.isEmpty(); )
        {
            List<HierarchyNode> next = pending.poll().getChildren();
            pending.addAll(next);
            read += next.size();
        }
    }

    @Override
    public String toString()
    {
        return text;
    }
}
