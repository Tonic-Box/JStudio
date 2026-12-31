package com.tonic.ui.hierarchy;

import com.tonic.model.Symbol;
import com.tonic.ui.core.component.BigTree;
import com.tonic.ui.core.component.LatestLoad;
import com.tonic.ui.core.component.Load;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Failures;

import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTree;
import javax.swing.KeyStroke;
import javax.swing.tree.DefaultTreeCellRenderer;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.function.Consumer;

/** A tree of classes or methods and how they build on each other. A double click or Enter opens one. */
final class HierarchyPanel extends ThemedJPanel
{

    private static final int READ_AHEAD = 2_000;
    private static final int ICON_SIZE = 14;
    private static final String OPEN = "open";

    private final Consumer<Symbol> open;
    private final BigTree tree = new BigTree(new HierarchyModel(new HierarchyNode("", List.of())));
    private final JLabel status = new JLabel("Reading the hierarchy...");
    private final LatestLoad load = new LatestLoad();

    /**
     * Creates the panel and starts to read what it shows.
     *
     * @param read makes the root of what is shown, off the event thread
     * @param open opens a class or method
     */
    HierarchyPanel(Load.Work<HierarchyNode> read, Consumer<Symbol> open)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.open = open;

        tree.setBackground(JStudioTheme.getBgTertiary());
        tree.setFont(JStudioTheme.getCodeFont(11));
        tree.setRootVisible(false);
        tree.setShowsRootHandles(true);
        tree.setToggleClickCount(0);
        tree.setCellRenderer(new Renderer());
        tree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    openNode(tree.getPathForLocation(e.getX(), e.getY()));
                }
            }
        });
        tree.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), OPEN);
        tree.getActionMap().put(OPEN, new AbstractAction()
        {
            @Override
            public void actionPerformed(ActionEvent e)
            {
                openNode(tree.getSelectionPath());
            }
        });

        JScrollPane scroll = new JScrollPane(tree);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        add(scroll, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        status.setForeground(JStudioTheme.getTextSecondary());
        add(status, BorderLayout.SOUTH);

        load.run(work ->
        {
            HierarchyNode root = read.run(work);
            root.readAhead(READ_AHEAD);
            return root;
        }, this::show, failure -> status.setText("The hierarchy could not be read: " + Failures.describe(failure)));
    }

    private void show(HierarchyNode root)
    {
        tree.show(new HierarchyModel(root), node -> ((HierarchyNode) node).isRead());
        status.setText("Double-click or press Enter to open. What is not in the project is gray.");
    }

    private void openNode(TreePath path)
    {
        HierarchyNode node = path == null ? null : (HierarchyNode) path.getLastPathComponent();
        if (node != null && node.getSymbol() != null)
        {
            open.accept(node.getSymbol());
        }
    }

    private static final class Renderer extends DefaultTreeCellRenderer
    {
        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean focused)
        {
            super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, focused);
            HierarchyNode node = (HierarchyNode) value;
            boolean heading = node.getSymbol() == null;
            Icon icon = heading ? null : Icons.getIcon(node.getIconName(), ICON_SIZE);
            setIcon(icon);
            setFont(tree.getFont().deriveFont(heading ? Font.BOLD : Font.PLAIN));
            setForeground(heading ? JStudioTheme.getAccent() : node.isInProject() ? JStudioTheme.getTextPrimary() : JStudioTheme.getTextSecondary());
            setBackgroundNonSelectionColor(JStudioTheme.getBgTertiary());
            setBackgroundSelectionColor(JStudioTheme.getSelection());
            setBorderSelectionColor(null);
            return this;
        }
    }
}
