package com.tonic.ui.core.component;

import javax.swing.JTree;
import javax.swing.tree.TreeModel;
import javax.swing.tree.TreePath;
import java.awt.Font;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.function.Predicate;

/** A tree that stays quick with hundreds of thousands of rows. All rows have the same height, and any number of nodes is opened or closed in one go. */
public class BigTree extends JTree
{

    private static final int MOST_OPEN = 10_000;
    private static final int ROW_PADDING = 4;
    private static final int LOWEST_ROW = 18;

    private transient List<TreePath> opening;

    /**
     * Creates the tree with its top level open.
     *
     * @param model the nodes
     */
    public BigTree(TreeModel model)
    {
        super(model);
        setLargeModel(true);
    }

    @Override
    public void setFont(Font font)
    {
        super.setFont(font);
        if (font != null)
        {
            setRowHeight(Math.max(LOWEST_ROW, getFontMetrics(font).getHeight() + ROW_PADDING));
        }
    }

    /**
     * Shows nodes, some of them open.
     *
     * @param model the nodes
     * @param open tells which nodes are open; one inside a closed node is not asked about, and the root is always open
     */
    public final void show(TreeModel model, Predicate<Object> open)
    {
        List<TreePath> paths = new ArrayList<>();
        TreePath root = new TreePath(model.getRoot());
        paths.add(root);
        collectOpen(model, root, open, paths);

        setUI(null);
        if (model == getModel())
        {
            clearToggledPaths();
        }
        else
        {
            setModel(model);
        }
        paths.forEach(path -> setExpandedState(path, true));

        opening = paths;
        updateUI();
        opening = null;

        if (getSelectionPath() != null && !isVisible(getSelectionPath()))
        {
            clearSelection();
        }
    }

    private static void collectOpen(TreeModel model, TreePath parent, Predicate<Object> open, List<TreePath> paths)
    {
        Object node = parent.getLastPathComponent();
        int count = model.getChildCount(node);
        for (int i = 0; i < count && paths.size() < MOST_OPEN; i++)
        {
            Object child = model.getChild(node, i);
            if (open.test(child) && !model.isLeaf(child))
            {
                TreePath path = parent.pathByAddingChild(child);
                paths.add(path);
                collectOpen(model, path, open, paths);
            }
        }
    }

    /** Opens all nodes, or as many as can be opened without delay, from the top. */
    public final void expandAll()
    {
        show(getModel(), node -> true);
    }

    /** Closes all nodes but the root. */
    public final void collapseAll()
    {
        show(getModel(), node -> false);
    }

    @Override
    public Enumeration<TreePath> getExpandedDescendants(TreePath parent)
    {
        return opening == null ? super.getExpandedDescendants(parent) : Collections.enumeration(opening);
    }
}
