package com.tonic.ui.hierarchy;

import javax.swing.event.TreeModelListener;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;

/** The nodes of a hierarchy as a tree that never changes. */
final class HierarchyModel implements TreeModel
{

    private final HierarchyNode root;

    HierarchyModel(HierarchyNode root)
    {
        this.root = root;
    }

    @Override
    public Object getRoot()
    {
        return root;
    }

    @Override
    public Object getChild(Object parent, int index)
    {
        return ((HierarchyNode) parent).getChildren().get(index);
    }

    @Override
    public int getChildCount(Object parent)
    {
        return ((HierarchyNode) parent).getChildren().size();
    }

    @Override
    public boolean isLeaf(Object node)
    {
        return getChildCount(node) == 0;
    }

    @Override
    public int getIndexOfChild(Object parent, Object child)
    {
        return ((HierarchyNode) parent).getChildren().indexOf(child);
    }

    @Override
    public void valueForPathChanged(TreePath path, Object newValue)
    {
        throw new UnsupportedOperationException();
    }

    @Override
    public void addTreeModelListener(TreeModelListener listener)
    {
    }

    @Override
    public void removeTreeModelListener(TreeModelListener listener)
    {
    }
}
