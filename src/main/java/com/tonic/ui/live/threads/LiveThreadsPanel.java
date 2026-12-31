package com.tonic.ui.live.threads;

import com.tonic.live.protocol.StackFrame;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.Showing;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.ThemedJScrollPane;
import com.tonic.ui.live.LiveTools;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/** The attached JVM's threads with a point-in-time sample of their stacks, where double-clicking a frame opens its method's source. */
public final class LiveThreadsPanel extends ThemedJPanel
{

    private static final int MAX_DEPTH = 64;

    private final LiveProject live;
    private final LiveTools tools;
    private final JButton refreshButton;
    private final JLabel statusLabel = new JLabel("Refresh to sample threads.");
    private final DefaultMutableTreeNode root = new DefaultMutableTreeNode("Threads");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(root);
    private final JTree tree = new JTree(treeModel);

    /**
     * Builds the panel with an empty thread tree.
     *
     * @param live the JVM and its project
     * @param tools opens a frame's source
     */
    public LiveThreadsPanel(LiveProject live, LiveTools tools)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.live = live;
        this.tools = tools;

        ThemedJPanel topBar = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 4));
        refreshButton = new JButton("Refresh", Icons.getIcon("refresh"));
        refreshButton.setFocusable(false);
        refreshButton.addActionListener(e -> refresh());
        statusLabel.setForeground(JStudioTheme.getTextSecondary());
        statusLabel.setFont(JStudioTheme.getUIFont(11));
        topBar.add(refreshButton);
        add(topBar, BorderLayout.NORTH);

        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setFont(JStudioTheme.getCodeFont(12));
        tree.getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        tree.setCellRenderer(new FrameTreeRenderer());
        tree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    navigateSelected();
                }
            }
        });
        add(new ThemedJScrollPane(tree), BorderLayout.CENTER);
        Showing.onShown(this, this::refreshOnce);

        ThemedJPanel south = new ThemedJPanel(BackgroundStyle.PRIMARY, new FlowLayout(FlowLayout.LEFT, 8, 2));
        south.add(statusLabel);
        add(south, BorderLayout.SOUTH);
    }

    private void refreshOnce()
    {
        if (root.isLeaf())
        {
            refresh();
        }
    }

    private void refresh()
    {
        refreshButton.setEnabled(false);
        statusLabel.setText("Sampling threads...");
        SwingWorkers.run(() -> live.getSession().getThreadStacks(MAX_DEPTH), this::populate, err ->
        {
            refreshButton.setEnabled(true);
            statusLabel.setText("Failed: " + Failures.describe(err));
        });
    }

    private void populate(List<ThreadStack> threads)
    {
        refreshButton.setEnabled(true);
        root.removeAllChildren();
        for (ThreadStack t : threads)
        {
            DefaultMutableTreeNode threadNode = new DefaultMutableTreeNode(t);
            for (StackFrame f : t.getFrames())
            {
                threadNode.add(new DefaultMutableTreeNode(f));
            }
            root.add(threadNode);
        }
        treeModel.reload();
        statusLabel.setText(threads.size() + " thread" + (threads.size() == 1 ? "" : "s") + " - double-click a frame to open its source");
    }

    private void navigateSelected()
    {
        TreePath path = tree.getSelectionPath();
        if (path == null)
        {
            return;
        }
        Object node = path.getLastPathComponent();
        if (node instanceof DefaultMutableTreeNode)
        {
            Object userObject = ((DefaultMutableTreeNode) node).getUserObject();
            if (userObject instanceof StackFrame)
            {
                StackFrame frame = (StackFrame) userObject;
                tools.openFrame(frame.getDeclaringClass(), frame.getMethod());
            }
        }
    }

    /** Writes the line of a frame. The JVM does not name the file of a method that was running when its class was read. */
    private static String placeOf(StackFrame frame)
    {
        if (frame.getLine() < 0)
        {
            return frame.getFile().isEmpty() ? "()" : "(" + frame.getFile() + ")";
        }
        return frame.getFile().isEmpty() ? "(line " + frame.getLine() + ")" : "(" + frame.getFile() + ":" + frame.getLine() + ")";
    }

    private final class FrameTreeRenderer extends DefaultTreeCellRenderer
    {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean hasFocus)
        {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);
            setBackgroundNonSelectionColor(JStudioTheme.getBgSecondary());
            setBackgroundSelectionColor(JStudioTheme.getSelection());
            setTextNonSelectionColor(JStudioTheme.getTextPrimary());
            setTextSelectionColor(JStudioTheme.getTextPrimary());
            Object userObject = value instanceof DefaultMutableTreeNode
                    ? ((DefaultMutableTreeNode) value).getUserObject() : value;
            if (userObject instanceof ThreadStack)
            {
                ThreadStack t = (ThreadStack) userObject;
                setText("\"" + t.getName() + "\"  [" + t.getStateEnum() + "]");
                if (!selected)
                {
                    setForeground(JStudioTheme.getAccent());
                }
            }
            else if (userObject instanceof StackFrame)
            {
                StackFrame f = (StackFrame) userObject;
                String cls = live.getNames().toProject().classAfter(f.getDeclaringClass());
                setText(DescriptorParser.extractSimpleName(cls) + "." + live.getNames().methodInProject(f.getDeclaringClass(), f.getMethod()) + placeOf(f));
            }
            setIcon(null);
            return this;
        }
    }
}
