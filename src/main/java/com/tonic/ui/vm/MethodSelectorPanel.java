package com.tonic.ui.vm;

import com.tonic.ui.core.component.Showing;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.event.events.ProjectChangedEvent;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.navigator.ClassTree;
import com.tonic.ui.navigator.NavigatorNode;
import com.tonic.service.ProjectService;
import com.tonic.ui.core.component.Typing;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.ThemeStyles;
import com.tonic.util.DescriptorParser;

import javax.swing.*;
import javax.swing.border.TitledBorder;
import javax.swing.tree.TreePath;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.function.Consumer;

/** A searchable class tree of the current project for picking one method with a double-click. */
public class MethodSelectorPanel extends ThemedJPanel
{

    private final ClassTree tree = new ClassTree();
    private final JTextField searchField;
    private final JLabel selectedLabel;
    private Consumer<MethodEntryModel> onMethodSelected;

    /** Creates an untitled selector loaded with the current project. */
    public MethodSelectorPanel()
    {
        this(null);
    }

    /**
     * Creates a selector loaded with the current project.
     *
     * @param title the border title, or null for no border
     */
    public MethodSelectorPanel(String title)
    {
        super(BackgroundStyle.PRIMARY, new BorderLayout(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));

        if (title != null)
        {
            setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), title, TitledBorder.LEFT, TitledBorder.TOP, null, JStudioTheme.getTextPrimary()));
        }

        JPanel topPanel = new JPanel(new BorderLayout(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));

        searchField = new JTextField();
        searchField.setBackground(JStudioTheme.getBgSecondary());
        searchField.setBorder(ThemeStyles.themedInputBorder(UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY, UIConstants.SPACING_SMALL));
        searchField.setToolTipText("Filter by class or method name");

        JLabel searchIcon = new JLabel(Icons.getIcon("search", UIConstants.ICON_SIZE_SMALL));
        searchIcon.setBorder(BorderFactory.createEmptyBorder(0, UIConstants.SPACING_SMALL, 0, 0));

        JPanel searchPanel = new JPanel(new BorderLayout());
        searchPanel.add(searchIcon, BorderLayout.WEST);
        searchPanel.add(searchField, BorderLayout.CENTER);

        topPanel.add(searchPanel, BorderLayout.CENTER);
        add(topPanel, BorderLayout.NORTH);


        JScrollPane scrollPane = new JScrollPane(tree);
        scrollPane.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        add(scrollPane, BorderLayout.CENTER);

        JPanel bottomPanel = new JPanel(new BorderLayout(UIConstants.SPACING_SMALL, UIConstants.SPACING_SMALL));
        bottomPanel.setBorder(BorderFactory.createEmptyBorder(UIConstants.SPACING_SMALL, 0, 0, 0));

        selectedLabel = new JLabel("Double-click a method to select it");
        selectedLabel.setForeground(JStudioTheme.getTextSecondary());
        selectedLabel.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
        bottomPanel.add(selectedLabel, BorderLayout.CENTER);

        add(bottomPanel, BorderLayout.SOUTH);

        setupListeners();
        Showing.onShown(this, this::refresh);
        Showing.listenWhileShown(this, ProjectLoadedEvent.class, event -> refresh());
        Showing.listenWhileShown(this, ProjectChangedEvent.class, event -> refresh());
    }

    private void setupListeners()
    {
        Typing.onTyped(searchField, this::filterTree);
        tree.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2)
                {
                    TreePath path = tree.getPathForLocation(e.getX(), e.getY());
                    if (path != null)
                    {
                        Object node = path.getLastPathComponent();
                        if (node instanceof NavigatorNode.MethodNode)
                        {
                            MethodEntryModel method = ((NavigatorNode.MethodNode) node).getMethodEntry();
                            showSelected(method);
                            if (onMethodSelected != null)
                            {
                                onMethodSelected.accept(method);
                            }
                        }
                    }
                }
            }
        });
    }

    private void filterTree()
    {
        tree.setFilter(searchField.getText().trim());
    }

    /** Shows the current project as it is now. */
    public void refresh()
    {
        tree.setProject(ProjectService.getInstance().getCurrentProject());
    }

    /**
     * Shows which method is selected.
     *
     * @param method the method
     */
    public void showSelected(MethodEntryModel method)
    {
        selectedLabel.setText(DescriptorParser.extractSimpleName(method.getMethodEntry().getOwnerName()) + "." + method.getDisplaySignature());
        selectedLabel.setForeground(JStudioTheme.getTextPrimary());
    }

    /**
     * Sets the listener told when a method is chosen by double-click.
     *
     * @param callback receives the chosen method; null for none
     */
    public void setOnMethodSelected(Consumer<MethodEntryModel> callback)
    {
        this.onMethodSelected = callback;
    }

    @Override
    public Dimension getPreferredSize()
    {
        Dimension pref = super.getPreferredSize();
        return new Dimension(Math.max(250, pref.width), Math.max(200, pref.height));
    }
}
