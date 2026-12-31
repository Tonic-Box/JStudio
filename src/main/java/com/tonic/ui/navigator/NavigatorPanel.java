package com.tonic.ui.navigator;

import com.tonic.ui.MainFrame;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.ColumnWidths;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.event.events.MethodSelectedEvent;
import com.tonic.event.events.ResourceSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.plugin.api.ui.NavigatorActionProvider;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToolBar;
import javax.swing.SwingUtilities;
import javax.swing.tree.TreePath;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** The class navigator tool window: a filterable tree of the project's packages, classes, members and resources. */
public class NavigatorPanel extends ThemedJPanel
{

    private final MainFrame mainFrame;
    private final ClassTree tree = new ClassTree();
    private final JTextField searchField;
    private final NavigatorContextMenuFactory contextMenuFactory;
    private final List<NavigatorActionProvider> actionProviders = new CopyOnWriteArrayList<>();

    /**
     * Builds the toolbar, search field, tree and loading overlay.
     *
     * @param mainFrame the window whose actions the context menu invokes
     */
    public NavigatorPanel(MainFrame mainFrame)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.mainFrame = mainFrame;

        setPreferredSize(new Dimension(ColumnWidths.CLASS_NAME, 0));
        setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, JStudioTheme.getBorder()));

        JToolBar toolbar = createToolbar();
        searchField = createSearchField();
        toolbar.add(searchField);

        add(toolbar, BorderLayout.NORTH);

        NavigatorActions actions = new NavigatorActions(this, mainFrame, this::selectClass);
        contextMenuFactory = new NavigatorContextMenuFactory(this, mainFrame, actions, actionProviders);
        tree.setToggleClickCount(0);

        tree.addTreeSelectionListener(e -> handleSelection());

        tree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    handleDoubleClick();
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

        tree.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_ENTER)
                {
                    handleDoubleClick();
                }
            }

            @Override
            public void keyTyped(KeyEvent e)
            {
                char c = e.getKeyChar();
                if (!Character.isISOControl(c))
                {
                    searchField.requestFocus();
                    searchField.setText(searchField.getText() + c);
                    searchField.setCaretPosition(searchField.getText().length());
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(tree);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());

        add(scrollPane, BorderLayout.CENTER);
    }

    private JToolBar createToolbar()
    {
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);
        tb.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        JButton collapseAllButton = new JButton(Icons.getIcon("close", 12));
        collapseAllButton.setToolTipText("Collapse All");
        collapseAllButton.setFocusable(false);
        collapseAllButton.setBorderPainted(false);
        collapseAllButton.setContentAreaFilled(false);
        collapseAllButton.addActionListener(e -> tree.collapseAll());
        tb.add(collapseAllButton);

        JButton expandAllButton = new JButton(Icons.getIcon("open", 12));
        expandAllButton.setToolTipText("Expand All");
        expandAllButton.setFocusable(false);
        expandAllButton.setBorderPainted(false);
        expandAllButton.setContentAreaFilled(false);
        expandAllButton.addActionListener(e -> tree.expandAll());
        tb.add(expandAllButton);

        JButton refreshButton = new JButton(Icons.getIcon("refresh"));
        refreshButton.setToolTipText("Refresh");
        refreshButton.setFocusable(false);
        refreshButton.setBorderPainted(false);
        refreshButton.setContentAreaFilled(false);
        refreshButton.addActionListener(e -> refresh());
        tb.add(refreshButton);

        return tb;
    }

    private JTextField createSearchField()
    {
        JTextField field = new JTextField();
        field.putClientProperty("JTextField.placeholderText", "Filter classes...");
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL), ThemeStyles.themedInputBorder(UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL)));

        Typing.onTyped(field, this::applyFilter);

        field.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
                {
                    field.setText("");
                    tree.requestFocus();
                }
                else if (e.getKeyCode() == KeyEvent.VK_DOWN)
                {
                    tree.requestFocus();
                    if (tree.getSelectionCount() == 0 && tree.getRowCount() > 0)
                    {
                        tree.setSelectionRow(0);
                    }
                }
            }
        });

        return field;
    }

    private void applyFilter()
    {
        tree.setFilter(searchField.getText().trim());
    }

    private void handleSelection()
    {
        TreePath path = tree.getSelectionPath();
        if (path == null) return;

        Object node = path.getLastPathComponent();
        if (node instanceof NavigatorNode.ClassNode)
        {
            ClassEntryModel classEntry = ((NavigatorNode.ClassNode) node).getClassEntry();
            mainFrame.getPropertiesPanel().showClass(classEntry);
        }
        else if (node instanceof NavigatorNode.MethodNode)
        {
            MethodEntryModel methodEntry = ((NavigatorNode.MethodNode) node).getMethodEntry();
            mainFrame.getPropertiesPanel().showMethod(methodEntry);
        }
        else if (node instanceof NavigatorNode.FieldNode)
        {
            FieldEntryModel fieldEntry = ((NavigatorNode.FieldNode) node).getFieldEntry();
            mainFrame.getPropertiesPanel().showField(fieldEntry);
        }
    }

    private void handleDoubleClick()
    {
        TreePath path = tree.getSelectionPath();
        if (path == null) return;

        Object node = path.getLastPathComponent();

        if (node instanceof NavigatorNode.ProjectNode ||
                node instanceof NavigatorNode.PackageNode ||
                node instanceof NavigatorNode.CategoryNode ||
                node instanceof NavigatorNode.ResourcesRootNode ||
                node instanceof NavigatorNode.ResourceFolderNode)
        {
            if (tree.isExpanded(path))
            {
                tree.collapsePath(path);
            }
            else
            {
                tree.expandPath(path);
            }
            return;
        }

        if (node instanceof NavigatorNode.ClassNode)
        {
            ClassEntryModel classEntry = ((NavigatorNode.ClassNode) node).getClassEntry();
            EventBus.getInstance().post(new ClassSelectedEvent(this, classEntry));
        }
        else if (node instanceof NavigatorNode.MethodNode)
        {
            MethodEntryModel methodEntry = ((NavigatorNode.MethodNode) node).getMethodEntry();
            EventBus.getInstance().post(new ClassSelectedEvent(this, methodEntry.getOwner()));
            EventBus.getInstance().post(new MethodSelectedEvent(this, methodEntry));
        }
        else if (node instanceof NavigatorNode.FieldNode)
        {
            FieldEntryModel fieldEntry = ((NavigatorNode.FieldNode) node).getFieldEntry();
            EventBus.getInstance().post(new ClassSelectedEvent(this, fieldEntry.getOwner()));
            SwingUtilities.invokeLater(() -> mainFrame.getEditorPanel().scrollToField(fieldEntry));
        }
        else if (node instanceof NavigatorNode.ResourceNode)
        {
            ResourceEntryModel resource = ((NavigatorNode.ResourceNode) node).getResource();
            EventBus.getInstance().post(new ResourceSelectedEvent(this, resource));
        }
    }

    /**
     * Shows a project without a filter.
     *
     * @param project the project to show
     */
    public void loadProject(ProjectModel project)
    {
        searchField.setText("");
        tree.setProject(project);
    }

    /** Empties the tree and the search field. */
    public void clear()
    {
        loadProject(null);
    }

    /** Shows the current project as it is now, keeping what is open and selected. */
    public void refresh()
    {
        tree.setProject(ProjectService.getInstance().getCurrentProject());
    }

    /** Focuses the search field and selects its text. */
    public void focusSearchField()
    {
        searchField.requestFocus();
        searchField.selectAll();
    }

    /**
     * Selects a class's node and scrolls it into view; does nothing if the class is not in the tree.
     *
     * @param className the class's internal name, with slashes
     */
    public void selectClass(String className)
    {
        tree.selectClass(className);
    }

    private void showContextMenu(MouseEvent e)
    {
        TreePath path = tree.getClosestPathForLocation(e.getX(), e.getY());
        if (path == null) return;

        tree.setSelectionPath(path);
        Object node = path.getLastPathComponent();

        JPopupMenu menu = contextMenuFactory.buildFor(node);

        if (menu.getComponentCount() > 0)
        {
            menu.show(tree, e.getX(), e.getY());
        }
    }

    /**
     * Registers a plugin context-menu provider.
     *
     * @param provider the provider, consulted each time a context menu opens
     */
    public void addActionProvider(NavigatorActionProvider provider)
    {
        actionProviders.add(provider);
    }

    /**
     * Unregisters a plugin context-menu provider.
     *
     * @param provider the provider to remove
     */
    public void removeActionProvider(NavigatorActionProvider provider)
    {
        actionProviders.remove(provider);
    }

}
