package com.tonic.ui.history;

import java.util.Set;
import java.util.stream.Collectors;
import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.service.ClassSources;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectService;
import com.tonic.service.history.HistoryDifference;
import com.tonic.service.history.LocalHistory;
import com.tonic.service.history.LocalHistoryService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JToolBar;
import javax.swing.JTree;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeWillExpandListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.event.ActionListener;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/** The local history browser: snapshots newest first, each expanding to the classes it changed, with diff, restore and delete. */
public final class LocalHistoryPanel extends ThemedJPanel
{

    private static final String LOADING = "Loading...";
    private static final String NO_DIFF = "(no differences from current)";
    private static final String ADDED = " (added since)";
    private static final String REMOVED = " (removed since)";

    private final MainFrame mainFrame;
    private final JTree tree;
    private final JLabel statusLabel;

    /**
     * Builds the toolbar, snapshot tree and status line.
     *
     * @param mainFrame the window that opens the diffs and creates the checkpoints
     */
    public LocalHistoryPanel(MainFrame mainFrame)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());
        this.mainFrame = mainFrame;

        add(buildToolbar(), BorderLayout.NORTH);

        tree = new JTree(new DefaultTreeModel(new DefaultMutableTreeNode()));
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setBackground(JStudioTheme.getBgPrimary());
        tree.setCellRenderer(new HistoryCellRenderer());
        tree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                ClassRow row = classRowAt(e);
                if (row != null && e.getClickCount() == 1)
                {
                    openDiff(row.snapshot, row.internalName);
                }
            }

            @Override
            public void mousePressed(MouseEvent e)
            {
                if (e.isPopupTrigger())
                {
                    showContextMenu(e);
                }
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                if (e.isPopupTrigger())
                {
                    showContextMenu(e);
                }
            }
        });
        tree.addMouseMotionListener(new MouseAdapter()
        {
            @Override
            public void mouseMoved(MouseEvent e)
            {
                tree.setCursor(classRowAt(e) != null ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
            }
        });
        tree.addTreeWillExpandListener(new TreeWillExpandListener()
        {
            @Override
            public void treeWillExpand(TreeExpansionEvent event)
            {
                DefaultMutableTreeNode node = (DefaultMutableTreeNode) event.getPath().getLastPathComponent();
                if (node.getUserObject() instanceof SnapRow && isUnloaded(node))
                {
                    populateSnapshot(node, ((SnapRow) node.getUserObject()).snapshot);
                }
            }

            @Override
            public void treeWillCollapse(TreeExpansionEvent event)
            {
            }
        });

        JScrollPane scroll = new JScrollPane(tree);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);

        statusLabel = new JLabel();
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(statusLabel, BorderLayout.SOUTH);

        LocalHistoryService.getInstance().addListener(this::refresh);
        refresh();
    }

    private JToolBar buildToolbar()
    {
        JToolBar toolbar = new JToolBar();
        toolbar.setFloatable(false);
        toolbar.setBorder(BorderFactory.createEmptyBorder(2, 4, 2, 4));
        toolbar.add(toolButton("Create Checkpoint", "save", e -> mainFrame.getProjectLifecycle().createCheckpoint()));
        toolbar.add(toolButton("Restore selected snapshot", "undo", e -> restoreSelected()));
        toolbar.add(toolButton("Delete selected snapshot", "delete", e -> deleteSelected()));
        toolbar.addSeparator();
        toolbar.add(toolButton("Refresh", "refresh", e -> refresh()));
        return toolbar;
    }

    private JButton toolButton(String tooltip, String icon, ActionListener action)
    {
        JButton button = new JButton(Icons.getIcon(icon));
        button.setToolTipText(tooltip);
        button.setFocusPainted(false);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setPreferredSize(new Dimension(28, 28));
        button.addActionListener(action);
        return button;
    }

    private void refresh()
    {
        LocalHistory history = LocalHistoryService.getInstance().getCurrent();
        List<Snapshot> snapshots = history == null ? List.of() : history.list();
        DefaultMutableTreeNode root = new DefaultMutableTreeNode();
        for (Snapshot snapshot : snapshots)
        {
            DefaultMutableTreeNode node = new DefaultMutableTreeNode(new SnapRow(snapshot));
            node.add(new DefaultMutableTreeNode(LOADING));
            root.add(node);
        }
        tree.setModel(new DefaultTreeModel(root));

        if (history == null)
        {
            statusLabel.setText("No project is open.");
        }
        else if (snapshots.isEmpty())
        {
            statusLabel.setText("No snapshots yet - they're created automatically before edits, on save, and on demand.");
        }
        else
        {
            statusLabel.setText(snapshots.size() + " snapshot" + (snapshots.size() == 1 ? "" : "s"));
        }
    }

    private static boolean isUnloaded(DefaultMutableTreeNode node)
    {
        return node.getChildCount() == 1
                && LOADING.equals(((DefaultMutableTreeNode) node.getChildAt(0)).getUserObject());
    }

    private void populateSnapshot(DefaultMutableTreeNode node, Snapshot snapshot)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        SwingWorkers.run(() -> ProjectEdits.differenceFrom(project, snapshot), difference -> showDifference(node, snapshot, project, difference), failure -> showOnly(node, "(could not be compared: " + Failures.describe(failure) + ")"));
    }

    private void showDifference(DefaultMutableTreeNode node, Snapshot snapshot, ProjectModel project, HistoryDifference difference)
    {
        if (difference.isEmpty())
        {
            showOnly(node, NO_DIFF);
            return;
        }
        node.removeAllChildren();
        for (String name : difference.getClasses())
        {
            String since = !snapshot.getClasses().containsKey(name) ? ADDED : project.getClass(name) == null ? REMOVED : "";
            node.add(new DefaultMutableTreeNode(new ClassRow(snapshot, name, since)));
        }
        for (String path : difference.getResources())
        {
            node.add(new DefaultMutableTreeNode(path + (!snapshot.getResources().containsKey(path) ? ADDED : project.getResource(path) == null ? REMOVED : "")));
        }
        ((DefaultTreeModel) tree.getModel()).nodeStructureChanged(node);
    }

    private void showOnly(DefaultMutableTreeNode node, String text)
    {
        node.removeAllChildren();
        node.add(new DefaultMutableTreeNode(text));
        ((DefaultTreeModel) tree.getModel()).nodeStructureChanged(node);
    }

    private void restoreSelected()
    {
        Snapshot snapshot = selectedSnapshot();
        if (snapshot == null)
        {
            JOptionPane.showMessageDialog(this, "Select a snapshot to restore.", "Restore", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this, "Restore the whole project to \"" + snapshot.getLabel() + "\" (" + time(snapshot) + ")?\nThe project as it is now stays in the history.", "Restore Snapshot", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION)
        {
            return;
        }
        Set<String> removed = ProjectService.getInstance().getCurrentProject().getUserClassNames().stream().filter(name -> !snapshot.getClasses().containsKey(name)).collect(Collectors.toSet());
        if (!ProjectLifecycle.confirmsRemoving(mainFrame, removed))
        {
            return;
        }
        LocalHistory history = LocalHistoryService.getInstance().getCurrent();
        restore("Restore " + snapshot.getLabel(), project ->
        {
            history.restore(snapshot);
            return null;
        });
    }

    private void restore(String label, ProjectEdits.Edit<Void, IOException> edit)
    {
        BackgroundEdit.start(this, ProjectService.getInstance().getCurrentProject(), label, Snapshot.Trigger.RESTORE, edit, restored -> mainFrame.getStatusBar().setMessage(label + ": done"));
    }

    private void deleteSelected()
    {
        Snapshot snapshot = selectedSnapshot();
        if (snapshot == null)
        {
            return;
        }
        int choice = JOptionPane.showConfirmDialog(this, "Delete snapshot \"" + snapshot.getLabel() + "\" (" + time(snapshot) + ")?", "Delete Snapshot", JOptionPane.YES_NO_OPTION);
        if (choice == JOptionPane.YES_OPTION)
        {
            LocalHistoryService.getInstance().getCurrent().delete(snapshot);
        }
    }

    private void showContextMenu(MouseEvent e)
    {
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        if (path == null)
        {
            return;
        }
        tree.setSelectionPath(path);
        Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        JPopupMenu menu = new JPopupMenu();
        if (userObject instanceof ClassRow)
        {
            ClassRow row = (ClassRow) userObject;
            JMenuItem diff = new JMenuItem("Show Diff vs Current");
            diff.addActionListener(ev -> openDiff(row.snapshot, row.internalName));
            menu.add(diff);
            JMenuItem restore = new JMenuItem(row.since.equals(ADDED) ? "Remove This Class" : "Restore This Class");
            restore.addActionListener(ev -> restoreClass(row.snapshot, row.internalName));
            menu.add(restore);
        }
        else if (userObject instanceof SnapRow)
        {
            JMenuItem restore = new JMenuItem("Restore Whole Project...");
            restore.addActionListener(ev -> restoreSelected());
            menu.add(restore);
            JMenuItem delete = new JMenuItem("Delete Snapshot...");
            delete.addActionListener(ev -> deleteSelected());
            menu.add(delete);
        }
        if (menu.getComponentCount() > 0)
        {
            menu.show(tree, e.getX(), e.getY());
        }
    }

    private void restoreClass(Snapshot snapshot, String internalName)
    {
        if (!snapshot.getClasses().containsKey(internalName) && !ProjectLifecycle.confirmsRemoving(mainFrame, Set.of(internalName)))
        {
            return;
        }
        LocalHistory history = LocalHistoryService.getInstance().getCurrent();
        restore("Restore class " + simpleName(internalName), project ->
        {
            history.restoreClass(snapshot, internalName);
            return null;
        });
    }

    private void openDiff(Snapshot snapshot, String internalName)
    {
        LocalHistory history = LocalHistoryService.getInstance().getCurrent();
        ClassEntryModel current = ProjectService.getInstance().getCurrentProject().getClass(internalName);
        BackgroundTask.start("Comparing " + simpleName(internalName), progress ->
        {
            byte[] oldBytes = history.classBytes(snapshot, internalName);
            String oldSource = oldBytes != null ? decompile(new ClassFile(new ByteArrayInputStream(oldBytes))) : "// (class not present in this snapshot)";
            String newSource = current != null ? decompile(current.getClassFile()) : "// (class not present in the current project)";
            return new HistoryDiffView.Comparison(oldSource, newSource);
        }, comparison ->
        {
            String id = "history-diff:" + snapshot.getId() + ":" + internalName;
            mainFrame.getEditorPanel().closeCustomView(id);
            mainFrame.getEditorPanel().openCustomView(id, "Diff: " + simpleName(internalName), Icons.getIcon("undo"), new HistoryDiffView("Snapshot " + time(snapshot), "Current", comparison));
        }, failure -> mainFrame.showError("The versions of " + simpleName(internalName) + " cannot be compared: " + Failures.describe(failure)));
    }

    private static String decompile(ClassFile classFile)
    {
        return ClassSources.writeAlone(classFile, () -> false).getText();
    }

    private Snapshot selectedSnapshot()
    {
        TreePath path = tree.getSelectionPath();
        if (path == null)
        {
            return null;
        }
        Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        if (userObject instanceof SnapRow)
        {
            return ((SnapRow) userObject).snapshot;
        }
        if (userObject instanceof ClassRow)
        {
            return ((ClassRow) userObject).snapshot;
        }
        return null;
    }

    private ClassRow classRowAt(MouseEvent e)
    {
        TreePath path = tree.getPathForLocation(e.getX(), e.getY());
        if (path == null)
        {
            return null;
        }
        Object userObject = ((DefaultMutableTreeNode) path.getLastPathComponent()).getUserObject();
        return userObject instanceof ClassRow ? (ClassRow) userObject : null;
    }

    private static String simpleName(String internalName)
    {
        int slash = internalName.lastIndexOf('/');
        return slash >= 0 ? internalName.substring(slash + 1) : internalName;
    }

    private static String time(Snapshot snapshot)
    {
        return new SimpleDateFormat("MMM d, HH:mm:ss").format(new Date(snapshot.getTimestampMs()));
    }

    private static final class SnapRow
    {
        final Snapshot snapshot;

        SnapRow(Snapshot snapshot)
        {
            this.snapshot = snapshot;
        }
    }

    private static final class ClassRow
    {
        final Snapshot snapshot;
        final String internalName;
        final String since;

        ClassRow(Snapshot snapshot, String internalName, String since)
        {
            this.snapshot = snapshot;
            this.internalName = internalName;
            this.since = since;
        }
    }

    private static final class HistoryCellRenderer extends DefaultTreeCellRenderer
    {
        @Override
        public Component getTreeCellRendererComponent(JTree t, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean focus)
        {
            super.getTreeCellRendererComponent(t, value, selected, expanded, leaf, row, focus);
            Object userObject = ((DefaultMutableTreeNode) value).getUserObject();
            if (userObject instanceof SnapRow)
            {
                SnapRow snap = (SnapRow) userObject;
                setText(time(snap.snapshot) + "   -   " + snap.snapshot.getLabel());
                setIcon(Icons.getIcon("undo"));
                if (!selected)
                {
                    setForeground(JStudioTheme.getTextPrimary());
                }
            }
            else if (userObject instanceof ClassRow)
            {
                setText(simpleName(((ClassRow) userObject).internalName) + ((ClassRow) userObject).since);
                setIcon(null);
                if (!selected)
                {
                    setForeground(JStudioTheme.getAccent());
                }
            }
            else if (userObject instanceof String)
            {
                setText((String) userObject);
                setIcon(null);
                if (!selected)
                {
                    setForeground(JStudioTheme.getTextSecondary());
                }
            }
            return this;
        }
    }
}
