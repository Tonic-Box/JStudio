package com.tonic.ui.vm.dialog.result;

import com.tonic.ui.core.component.BigTree;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.live.value.ValueParser;
import com.tonic.service.vm.model.MethodCall;
import com.tonic.ui.vm.testgen.TestGeneratorDialog;

import javax.swing.*;
import javax.swing.text.*;
import javax.swing.tree.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

/** Shows a traced run's calls as a filterable tree or indented list, with a context menu to generate a test from one call. */
public class CallTracePanel extends ThemedJPanel
{

    private static final int LONGEST_VALUE = 40;

    private final JTextField filterField;
    private final JButton expandAllBtn;
    private final JButton collapseAllBtn;

    private final CardLayout cardLayout;
    private final JPanel viewContainer;

    private final DefaultMutableTreeNode rootNode = new DefaultMutableTreeNode("Call Trace");
    private final DefaultTreeModel treeModel = new DefaultTreeModel(rootNode);
    private final BigTree callTree = new BigTree(treeModel);

    private final JTextPane listPane;

    private List<MethodCall> currentCalls = new ArrayList<>();

    private static Color entryColor()
    {
        return JStudioTheme.getInfo();
    }

    private static Color exitColor()
    {
        return JStudioTheme.getSuccess();
    }

    private static Color exceptionColor()
    {
        return JStudioTheme.getError();
    }

    /** Creates the panel showing no trace. */
    public CallTracePanel()
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout());

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL + 1, 3));
        toolbar.setBackground(JStudioTheme.getBgSecondary());
        toolbar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        ButtonGroup viewGroup = new ButtonGroup();
        JToggleButton treeViewBtn = new JToggleButton("Tree", true);
        treeViewBtn.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        treeViewBtn.addActionListener(e -> showTreeView());

        JToggleButton listViewBtn = new JToggleButton("List");
        listViewBtn.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        listViewBtn.addActionListener(e -> showListView());

        viewGroup.add(treeViewBtn);
        viewGroup.add(listViewBtn);

        filterField = new JTextField(15);
        filterField.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        filterField.setToolTipText("Filter by method name");
        filterField.addActionListener(e -> applyFilter());

        expandAllBtn = new JButton("Expand All");
        expandAllBtn.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        expandAllBtn.addActionListener(e -> callTree.expandAll());

        collapseAllBtn = new JButton("Collapse");
        collapseAllBtn.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        collapseAllBtn.addActionListener(e -> callTree.collapseAll());

        toolbar.add(treeViewBtn);
        toolbar.add(listViewBtn);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(new JLabel("Filter:"));
        toolbar.add(filterField);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(expandAllBtn);
        toolbar.add(collapseAllBtn);

        add(toolbar, BorderLayout.NORTH);

        cardLayout = new CardLayout();
        viewContainer = new JPanel(cardLayout);

        callTree.setBackground(JStudioTheme.getBgPrimary());
        callTree.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));
        callTree.setCellRenderer(new CallTreeCellRenderer());
        callTree.setRootVisible(false);
        callTree.setShowsRootHandles(true);
        callTree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mousePressed(MouseEvent e)
            {
                handleTreePopup(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                handleTreePopup(e);
            }
        });

        JScrollPane treeScroll = new JScrollPane(callTree);
        treeScroll.setBorder(BorderFactory.createEmptyBorder());
        viewContainer.add(treeScroll, "tree");

        listPane = new JTextPane();
        listPane.setEditable(false);
        listPane.setBackground(JStudioTheme.getBgPrimary());
        listPane.setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));

        JScrollPane listScroll = new JScrollPane(listPane);
        listScroll.setBorder(BorderFactory.createEmptyBorder());
        viewContainer.add(listScroll, "list");

        add(viewContainer, BorderLayout.CENTER);

        showEmpty();
    }

    /** Clears both views and forgets the current calls. */
    public void showEmpty()
    {
        update(List.of());
    }

    /**
     * Shows a traced run's calls in both views.
     *
     * @param calls the calls in the order they started, or null for none
     */
    public void update(List<MethodCall> calls)
    {
        this.currentCalls = calls != null ? new ArrayList<>(calls) : new ArrayList<>();
        buildTreeView();
        buildListView();
    }

    private void buildTreeView()
    {
        rootNode.removeAllChildren();

        if (currentCalls.isEmpty())
        {
            treeModel.reload();
            return;
        }

        Deque<DefaultMutableTreeNode> stack = new ArrayDeque<>();
        stack.push(rootNode);

        for (MethodCall call : currentCalls)
        {
            int depth = call.getDepth();

            while (stack.size() > depth + 1)
            {
                stack.pop();
            }

            DefaultMutableTreeNode node = new DefaultMutableTreeNode(call);
            DefaultMutableTreeNode parent = stack.peek();
            if (parent == null)
            {
                parent = rootNode;
                stack.push(rootNode);
            }
            parent.add(node);
            stack.push(node);
        }

        treeModel.reload();
        callTree.expandAll();
    }

    private void buildListView()
    {
        StyledDocument lines = new DefaultStyledDocument();
        if (currentCalls.isEmpty())
        {
            appendLine(lines, "(No trace data)", JStudioTheme.getTextPrimary());
        }
        for (MethodCall call : currentCalls)
        {
            String indent = "  ".repeat(call.getDepth());
            String arguments = Arrays.stream(call.getArguments()).map(argument -> ValueParser.describe(argument, LONGEST_VALUE)).collect(Collectors.joining(", "));
            appendLine(lines, indent + "\u2192 " + nameOf(call) + "(" + arguments + ")", entryColor());
            if (call.isExceptional())
            {
                appendLine(lines, indent + "\u2190 " + nameOf(call) + " [EXCEPTION]", exceptionColor());
            }
            else if (!call.isVoid())
            {
                appendLine(lines, indent + "\u2190 " + nameOf(call) + " \u2192 " + ValueParser.describe(call.getReturnValue(), LONGEST_VALUE), exitColor());
            }
        }
        listPane.setDocument(lines);
        listPane.setCaretPosition(0);
    }

    private static String nameOf(MethodCall call)
    {
        return call.getSimpleOwnerName() + "." + call.getMethodName();
    }

    private static void appendLine(StyledDocument lines, String text, Color color)
    {
        SimpleAttributeSet style = new SimpleAttributeSet();
        StyleConstants.setForeground(style, color);
        try
        {
            lines.insertString(lines.getLength(), text + "\n", style);
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private void showTreeView()
    {
        cardLayout.show(viewContainer, "tree");
        expandAllBtn.setEnabled(true);
        collapseAllBtn.setEnabled(true);
    }

    private void showListView()
    {
        cardLayout.show(viewContainer, "list");
        expandAllBtn.setEnabled(false);
        collapseAllBtn.setEnabled(false);
    }

    private void applyFilter()
    {
        String filter = filterField.getText().toLowerCase().trim();
        if (filter.isEmpty())
        {
            buildTreeView();
            buildListView();
            return;
        }

        List<MethodCall> filtered = new ArrayList<>();
        for (MethodCall call : currentCalls)
        {
            if (call.getMethodName().toLowerCase().contains(filter) ||
                    call.getOwnerClass().toLowerCase().contains(filter))
            {
                filtered.add(call);
            }
        }

        List<MethodCall> original = currentCalls;
        currentCalls = filtered;
        buildTreeView();
        buildListView();
        currentCalls = original;
    }

    private void handleTreePopup(MouseEvent e)
    {
        if (!e.isPopupTrigger())
        {
            return;
        }

        TreePath path = callTree.getClosestPathForLocation(e.getX(), e.getY());
        if (path == null)
        {
            return;
        }

        callTree.setSelectionPath(path);

        DefaultMutableTreeNode node = (DefaultMutableTreeNode) path.getLastPathComponent();
        Object userObj = node.getUserObject();
        if (!(userObj instanceof MethodCall))
        {
            return;
        }

        MethodCall call = (MethodCall) userObj;

        JPopupMenu popup = new JPopupMenu();
        JMenuItem generateTestItem = new JMenuItem("Generate JUnit Test...");
        generateTestItem.addActionListener(ev -> openTestDialogForCall(call));
        popup.add(generateTestItem);

        popup.show(callTree, e.getX(), e.getY());
    }

    private void openTestDialogForCall(MethodCall call)
    {
        Window owner = SwingUtilities.getWindowAncestor(this);
        TestGeneratorDialog dialog = new TestGeneratorDialog(owner);
        dialog.setMethodCall(call);
        dialog.setVisible(true);
    }

    private static class CallTreeCellRenderer extends DefaultTreeCellRenderer
    {
        public CallTreeCellRenderer()
        {
            setBackgroundNonSelectionColor(JStudioTheme.getBgPrimary());
            setBackgroundSelectionColor(JStudioTheme.getSelection());
            setTextNonSelectionColor(JStudioTheme.getTextPrimary());
            setTextSelectionColor(JStudioTheme.getTextPrimary());
        }

        @Override
        public Component getTreeCellRendererComponent(JTree tree, Object value, boolean sel, boolean expanded, boolean leaf, int row, boolean hasFocus)
        {
            super.getTreeCellRendererComponent(tree, value, sel, expanded, leaf, row, hasFocus);
            setIcon(null);

            if (value instanceof DefaultMutableTreeNode)
            {
                Object userObj = ((DefaultMutableTreeNode) value).getUserObject();
                if (userObj instanceof MethodCall)
                {
                    MethodCall call = (MethodCall) userObj;
                    StringBuilder text = new StringBuilder();
                    text.append(call.getShortSignature());

                    if (!call.isVoid() && !call.isExceptional())
                    {
                        text.append(" \u2192 ").append(ValueParser.describe(call.getReturnValue(), LONGEST_VALUE));
                    }

                    long durationNanos = call.getDurationNanos();
                    if (durationNanos > 0)
                    {
                        double ms = durationNanos / 1_000_000.0;
                        text.append(String.format("  [%.2fms]", ms));
                    }

                    setText(text.toString());

                    if (!sel)
                    {
                        if (call.isExceptional())
                        {
                            setForeground(exceptionColor());
                        }
                        else
                        {
                            setForeground(entryColor());
                        }
                    }
                }
            }

            return this;
        }
    }
}
