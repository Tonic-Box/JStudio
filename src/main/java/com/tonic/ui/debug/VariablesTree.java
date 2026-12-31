package com.tonic.ui.debug;

import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.Variable;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;
import com.tonic.util.Html;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPopupMenu;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.ToolTipManager;
import javax.swing.event.TreeExpansionEvent;
import javax.swing.event.TreeExpansionListener;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.DefaultTreeModel;
import javax.swing.tree.TreePath;
import javax.swing.tree.TreeSelectionModel;
import java.awt.Color;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;

/** The variables of an activation, with the fields and elements of their values below them. Nodes that were open stay open from one stop to the next, and values that changed stand out. */
final class VariablesTree extends JTree
{
    private static final int LONGEST_TEXT = 200;
    private static final int LONGEST_EDITED = 1000;
    private static final String OPERANDS = "Operand stack";

    private final transient Runnable changed;
    private final Set<String> open = new HashSet<>(Set.of("/" + OPERANDS));
    private Map<String, String> before = Map.of();
    private Map<String, String> now = new HashMap<>();
    private transient DebugSession session;

    /** A variable, a group of them or a note. */
    private static final class Node extends DefaultMutableTreeNode
    {
        private final transient Variable variable;
        private final String path;
        private boolean read;
        private boolean different;

        private Node(String text, String path, Variable variable)
        {
            super(text);
            this.path = path;
            this.variable = variable;
        }
    }

    VariablesTree(Runnable changed)
    {
        super(new DefaultTreeModel(new Node("", "", null)));
        this.changed = changed;
        setRootVisible(false);
        setShowsRootHandles(true);
        setToggleClickCount(0);
        getSelectionModel().setSelectionMode(TreeSelectionModel.SINGLE_TREE_SELECTION);
        setCellRenderer(new Renderer());
        ToolTipManager.sharedInstance().registerComponent(this);
        addTreeExpansionListener(new TreeExpansionListener()
        {
            @Override
            public void treeExpanded(TreeExpansionEvent event)
            {
                Node node = (Node) event.getPath().getLastPathComponent();
                open.add(node.path);
                read(node);
            }

            @Override
            public void treeCollapsed(TreeExpansionEvent event)
            {
                open.remove(((Node) event.getPath().getLastPathComponent()).path);
            }
        });
        addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent event)
            {
                Node node = nodeAt(event);
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event) && node != null)
                {
                    edit(node);
                }
            }

            @Override
            public void mousePressed(MouseEvent event)
            {
                showMenu(event);
            }

            @Override
            public void mouseReleased(MouseEvent event)
            {
                showMenu(event);
            }
        });
        getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("F2"), "set");
        getActionMap().put("set", new AbstractAction()
        {
            @Override
            public void actionPerformed(ActionEvent event)
            {
                if (getSelectionPath() != null)
                {
                    edit((Node) getSelectionPath().getLastPathComponent());
                }
            }
        });
    }

    private Node nodeAt(MouseEvent event)
    {
        TreePath path = getPathForLocation(event.getX(), event.getY());
        return path == null ? null : (Node) path.getLastPathComponent();
    }

    private void showMenu(MouseEvent event)
    {
        Node node = event.isPopupTrigger() ? nodeAt(event) : null;
        if (node == null || node.variable == null)
        {
            return;
        }
        setSelectionPath(new TreePath(node.getPath()));
        JPopupMenu menu = new JPopupMenu();
        JMenuItem set = new JMenuItem("Set Value...");
        set.setEnabled(node.variable.isEditable());
        set.addActionListener(e -> edit(node));
        JMenuItem copy = new JMenuItem("Copy Value");
        copy.addActionListener(e -> Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(node.variable.getValue()), null));
        menu.add(set);
        menu.add(copy);
        menu.show(this, event.getX(), event.getY());
    }

    private void edit(Node node)
    {
        Variable variable = node.variable;
        if (variable == null || !variable.isEditable())
        {
            return;
        }
        boolean writable = !variable.hasParts() && variable.getValue().length() < LONGEST_EDITED;
        Object text = JOptionPane.showInputDialog(this, "New value of " + variable.getName() + " (" + variable.getType() + "):", "Set Value", JOptionPane.PLAIN_MESSAGE, null, null, writable ? variable.getValue() : "");
        DebugSession asked = session;
        if (text == null || asked == null)
        {
            return;
        }
        asked.assign(variable, text.toString()).whenComplete((done, failure) -> SwingUtilities.invokeLater(() ->
        {
            if (failure instanceof CancellationException)
            {
                return;
            }
            if (failure != null)
            {
                JOptionPane.showMessageDialog(this, variable.getName() + " was not changed: " + Failures.describe(failure), "Set Value", JOptionPane.WARNING_MESSAGE);
            }
            changed.run();
        }));
    }

    /**
     * Shows the variables of an activation.
     *
     * @param shown the session they belong to
     * @param variables the variables
     * @param operands the operand stack, or null when the program does not show it
     */
    void show(DebugSession shown, List<Variable> variables, List<Variable> operands)
    {
        String selected = getSelectionPath() == null ? null : ((Node) getSelectionPath().getLastPathComponent()).path;
        session = shown;
        before = now;
        now = new HashMap<>();
        Node root = new Node("", "", null);
        root.read = true;
        add(root, variables);
        Node stack = new Node(OPERANDS, "/" + OPERANDS, null);
        stack.read = true;
        if (operands != null)
        {
            add(stack, operands);
            root.add(stack);
        }
        setModel(new DefaultTreeModel(root));
        openAgain(root);
        select(root, selected);
    }

    private void select(Node parent, String path)
    {
        for (int i = 0; i < parent.getChildCount(); i++)
        {
            Node child = (Node) parent.getChildAt(i);
            if (child.path.equals(path))
            {
                setSelectionPath(new TreePath(child.getPath()));
            }
        }
    }

    /** Shows nothing, as while the program runs. */
    void clear()
    {
        session = null;
        setModel(new DefaultTreeModel(new Node("", "", null)));
    }

    /** Forgets the values seen so far, as when another activation is shown. */
    void forgetValues()
    {
        now = new HashMap<>();
    }

    private void add(Node parent, List<Variable> variables)
    {
        for (Variable variable : variables)
        {
            Node node = new Node(variable.getName(), parent.path + "/" + variable.getName(), variable);
            String earlier = before.get(node.path);
            node.different = earlier != null && !earlier.equals(variable.getValue());
            now.put(node.path, variable.getValue());
            if (variable.hasParts())
            {
                node.add(new Node("...", node.path + "/...", null));
            }
            parent.add(node);
        }
    }

    private void openAgain(Node parent)
    {
        for (int i = 0; i < parent.getChildCount(); i++)
        {
            Node child = (Node) parent.getChildAt(i);
            if (child.getChildCount() > 0 && open.contains(child.path))
            {
                expandPath(new TreePath(child.getPath()));
            }
        }
    }

    private void read(Node node)
    {
        if (node.read || session == null)
        {
            return;
        }
        node.read = true;
        CompletableFuture<List<Variable>> parts = session.partsOf(node.variable);
        parts.whenComplete((variables, failure) -> SwingUtilities.invokeLater(() ->
        {
            if (node.getRoot() != getModel().getRoot() || parts.isCancelled())
            {
                return;
            }
            node.removeAllChildren();
            if (failure != null)
            {
                node.add(new Node("Not readable: " + Failures.describe(failure), node.path + "/...", null));
            }
            else if (variables.isEmpty())
            {
                node.add(new Node("Empty", node.path + "/...", null));
            }
            else
            {
                add(node, variables);
            }
            ((DefaultTreeModel) getModel()).nodeStructureChanged(node);
            openAgain(node);
        }));
    }

    /** Writes the name, the type and the value in colors of their own. */
    private static final class Renderer extends DefaultTreeCellRenderer
    {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean focused)
        {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focused);
            Node node = (Node) value;
            setIcon(null);
            setToolTipText(null);
            setBackgroundNonSelectionColor(null);
            Color text = JStudioTheme.getTextPrimary();
            setForeground(node.variable == null ? JStudioTheme.getTextSecondary() : text);
            if (node.variable != null)
            {
                String shown = node.variable.getValue();
                String color = Html.color(node.different ? JStudioTheme.getWarning() : text);
                setText("<html>" + Html.escape(node.variable.getName()) + " <font color='" + Html.color(JStudioTheme.getTextSecondary()) + "'>" + Html.escape(node.variable.getType()) + "</font> = <font color='" + color + "'>" + Html.escape(shown.length() > LONGEST_TEXT ? shown.substring(0, LONGEST_TEXT) + "..." : shown) + "</font></html>");
                setToolTipText(node.variable.isEditable() ? "Double-click to set the value" : null);
            }
            return this;
        }
    }
}
