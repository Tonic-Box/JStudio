package com.tonic.ui.navigator;

import com.tonic.model.ProjectModel;
import com.tonic.ui.core.component.BigTree;
import com.tonic.ui.core.component.CoalescedLoad;
import lombok.RequiredArgsConstructor;

import javax.swing.ToolTipManager;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Callable;

/** The tree of a project's packages, classes, members and resources, which can be filtered by name. It is put together off the event thread. */
public final class ClassTree extends BigTree
{

    private final transient CoalescedLoad load = new CoalescedLoad(this::prepare, this::display);
    private transient ProjectModel project;
    private transient String filter = "";
    private transient Contents shown = Contents.of(null, "");
    private transient Set<String> open = Set.of();
    private transient String wantedClass;

    /** Creates the tree without a project. */
    public ClassTree()
    {
        super(new DefaultTreeModel(ProjectTree.of(null, "").getRoot()));
        setCellRenderer(new ClassTreeCellRenderer());
        setRootVisible(true);
        setShowsRootHandles(true);
        getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    /**
     * Shows a project as it is now. What is open and selected stays so if it was shown before.
     *
     * @param project the project, or null for none
     */
    public void setProject(ProjectModel project)
    {
        if (project != this.project)
        {
            this.project = project;
            wantedClass = null;
            show(Contents.of(null, ""));
            open = Set.of();
        }
        load.changed();
    }

    /**
     * Shows only the classes and resources with a text in their name, and the classes with such a method.
     *
     * @param filter the text, whatever its case; empty for everything
     */
    public void setFilter(String filter)
    {
        if (!filter.equals(this.filter))
        {
            this.filter = filter;
            load.changed();
        }
    }

    /**
     * Selects a class and scrolls to it, once the tree has it if it is being put together.
     *
     * @param className the internal name of the class
     */
    public void selectClass(String className)
    {
        wantedClass = className;
        selectWantedClass();
    }

    private Callable<Contents> prepare()
    {
        ProjectModel wanted = project;
        String text = filter;
        return () -> Contents.of(wanted, text);
    }

    private void display(Contents contents)
    {
        if (contents.project == project)
        {
            show(contents);
            selectWantedClass();
        }
    }

    private void show(Contents contents)
    {
        if (shown.filter.isEmpty())
        {
            open = openKeys();
        }
        TreePath selected = getSelectionPath();
        shown = contents;
        show(new DefaultTreeModel(contents.tree.getRoot()), contents.filter.isEmpty() ? node -> open.contains(((NavigatorNode) node).getKey()) : node -> ((NavigatorNode) node).leadsToMatch());

        NavigatorNode kept = selected == null ? null : contents.tree.find((NavigatorNode) selected.getLastPathComponent());
        if (kept != null)
        {
            setSelectionPath(new TreePath(kept.getPath()));
        }
    }

    private Set<String> openKeys()
    {
        Set<String> keys = new HashSet<>();
        Enumeration<TreePath> paths = getExpandedDescendants(getPathForRow(0));
        while (paths != null && paths.hasMoreElements())
        {
            keys.addAll(((NavigatorNode) paths.nextElement().getLastPathComponent()).getOpenKeys());
        }
        return keys;
    }

    private void selectWantedClass()
    {
        if (wantedClass == null || load.isPending())
        {
            return;
        }
        NavigatorNode node = shown.tree.findClass(wantedClass);
        wantedClass = null;
        if (node != null)
        {
            TreePath path = new TreePath(node.getPath());
            setSelectionPath(path);
            scrollPathToVisible(path);
        }
    }

    /** What the tree shows. */
    @RequiredArgsConstructor
    private static final class Contents
    {

        private final ProjectModel project;
        private final String filter;
        private final ProjectTree tree;

        private static Contents of(ProjectModel project, String filter)
        {
            return new Contents(project, filter, ProjectTree.of(project, filter));
        }
    }
}
