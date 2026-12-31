package com.tonic.ui;

import com.tonic.plugin.gui.GuiPluginManager;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.bottom.BottomPanel;
import com.tonic.ui.bottom.BottomToolbar;
import com.tonic.ui.bottom.NoteCommands;
import com.tonic.ui.command.CommandKeys;
import com.tonic.ui.command.CommandList;
import com.tonic.ui.command.CommandMenuBar;
import com.tonic.ui.command.MainCommands;
import com.tonic.ui.console.ConsolePanel;
import com.tonic.ui.core.component.ToolWindowPane;
import com.tonic.ui.debug.DebugCommands;
import com.tonic.ui.dialog.DialogManager;
import com.tonic.ui.dialog.MappingActions;
import com.tonic.ui.dialog.RenameActions;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.editor.TextSettings;
import com.tonic.ui.editor.ViewMode;
import com.tonic.ui.file.ClassExports;
import com.tonic.ui.hierarchy.HierarchyActions;
import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.ui.layout.Arrangement;
import com.tonic.ui.layout.LayoutBook;
import com.tonic.ui.layout.LayoutController;
import com.tonic.ui.layout.Presets;
import com.tonic.ui.layout.RearrangeOverlay;
import com.tonic.ui.layout.Stacks;
import com.tonic.ui.live.LiveTools;
import com.tonic.ui.navigator.NavigatorPanel;
import com.tonic.ui.properties.PropertiesPanel;
import com.tonic.ui.query.QueryExplorerPanel;
import com.tonic.ui.run.ProgramRuns;
import com.tonic.ui.update.UpdateManager;
import com.tonic.ui.vm.VmCommands;
import com.tonic.util.Settings;
import lombok.Getter;

import javax.swing.ImageIcon;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.dnd.DnDConstants;
import java.awt.dnd.DropTarget;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/** The main application window: it makes the parts, puts them together and gives them to one another. What the user can do in it is in MainCommands. */
@Getter
public final class MainFrame extends JFrame
{
    private final LayoutController layoutController;
    private final RearrangeOverlay rearrange;
    private final StatusBar statusBar = new StatusBar();
    private final ConsolePanel consolePanel = new ConsolePanel();
    private final PropertiesPanel propertiesPanel = new PropertiesPanel();
    private final ToolWindowPane rightToolWindow = new ToolWindowPane();
    private final BottomToolbar bottomToolbar = new BottomToolbar();
    private final NavigatorPanel navigatorPanel;
    private final EditorPanel editorPanel;
    private final BottomPanel sidePanel;
    private final QueryExplorerPanel queryExplorerPanel;
    private final MainToolbar toolbar;

    private final Navigation navigation;
    private final ProjectLifecycle projectLifecycle;
    private final ClassExports classExports;
    private final RenameActions renameActions;
    private final MappingActions mappingActions;
    private final HierarchyActions hierarchyActions;
    private final DialogManager dialogs;
    private final LiveTools liveTools;
    private final ProgramRuns programRuns;
    private final DebugCommands debugCommands;
    private final VmCommands vmCommands;
    private final NoteCommands noteCommands;
    private final TextSettings textSettings;
    private final UpdateManager updateManager;
    private final ProjectViews projectViews;
    private final CommandList commands;
    private final MainCommands mainCommands;

    /** Creates the main window, restores its layout and settings, and loads plugins once it is built. */
    public MainFrame()
    {
        super(JStudio.APP_NAME + " " + JStudio.APP_VERSION);
        navigatorPanel = new NavigatorPanel(this);
        editorPanel = new EditorPanel(this);
        sidePanel = new BottomPanel(this);
        queryExplorerPanel = new QueryExplorerPanel(this);

        navigation = new Navigation(editorPanel, statusBar);
        projectLifecycle = new ProjectLifecycle(this);
        classExports = new ClassExports(this);
        renameActions = new RenameActions(this);
        mappingActions = new MappingActions(this);
        hierarchyActions = new HierarchyActions(this);
        dialogs = new DialogManager(this);
        programRuns = new ProgramRuns(this);
        debugCommands = new DebugCommands(this);
        vmCommands = new VmCommands(this);
        noteCommands = new NoteCommands(this);
        textSettings = new TextSettings(editorPanel, statusBar);
        updateManager = new UpdateManager(this);

        layoutController = new LayoutController(navigatorPanel, bottomToolbar);
        rearrange = new RearrangeOverlay(getRootPane(), layoutController);
        connectLayout();
        liveTools = new LiveTools(this, rightToolWindow);
        projectViews = new ProjectViews(this);
        commands = new CommandList(this::showWarning);
        mainCommands = new MainCommands(this, commands);
        toolbar = new MainToolbar(mainCommands, editorPanel);

        arrange();
        bindKeys();
        prepareWindow();
        ConsoleLogService.getInstance().addListener(consolePanel::log);
        debugCommands.listen();
        projectViews.listen();
        SwingUtilities.invokeLater(updateManager::checkOnStartup);
        SwingUtilities.invokeLater(() -> GuiPluginManager.getInstance().bootstrap(this));
    }

    private void connectLayout()
    {
        editorPanel.setHost(layoutController);
        sidePanel.setHost(layoutController);
        sidePanel.setEditorPanel(editorPanel);
        sidePanel.setConsolePanel(consolePanel);
        sidePanel.setOnAllTabsClosed(layoutController::collapseBottom);
        sidePanel.setOnTabOpened(layoutController::expandBottom);
        sidePanel.setCollapseHost(new BottomPanel.CollapseHost()
        {
            @Override
            public boolean isCollapsed()
            {
                return layoutController.isBottomCollapsed();
            }

            @Override
            public void collapse()
            {
                layoutController.collapseBottom();
            }

            @Override
            public void expand()
            {
                layoutController.expandBottom();
            }
        });
        rightToolWindow.setHost(layoutController);
        rightToolWindow.setMoveListener(new ToolWindowMover(layoutController)::move);
        rightToolWindow.addTool("Inspector", propertiesPanel);
        rightToolWindow.addTool("Query", queryExplorerPanel);
    }

    private void arrange()
    {
        bottomToolbar.addButtons(commands, mainCommands.getDebugger(), mainCommands.getConsole(), mainCommands.getHistory(), mainCommands.getBookmarks(), mainCommands.getComments());
        layoutController.show(Presets.asLaunched(LayoutBook.load(LayoutBook.defaultPath())));

        JPanel contentPane = new JPanel(new BorderLayout());
        contentPane.add(toolbar, BorderLayout.NORTH);
        contentPane.add(layoutController.buildCenter(), BorderLayout.CENTER);
        contentPane.add(statusBar, BorderLayout.SOUTH);
        setContentPane(contentPane);
        setJMenuBar(new CommandMenuBar(commands));
    }

    private void bindKeys()
    {
        CommandKeys keys = new CommandKeys(commands);
        keys.bind(getRootPane());
        layoutController.setTornOutListener(keys::bind);
    }

    private void prepareWindow()
    {
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(800, 600));
        setIconImage(new ImageIcon(MainFrame.class.getResource("/com/tonic/ui/icon.png")).getImage());

        Settings settings = Settings.getInstance();
        setBounds(WindowPlacement.choose(settings.getWindowBounds()));
        if (settings.isWindowMaximized())
        {
            setExtendedState(JFrame.MAXIMIZED_BOTH);
        }

        addWindowListener(new WindowAdapter()
        {
            @Override
            public void windowClosing(WindowEvent event)
            {
                exitApplication();
            }
        });
        new DropTarget(this, DnDConstants.ACTION_COPY_OR_MOVE, new DropTargetAdapter()
        {
            @Override
            public void drop(DropTargetDropEvent event)
            {
                projectLifecycle.handleFileDrop(event);
            }
        });
    }

    /** Exits after asking about unsaved work, saving settings and the layout and shutting plugins down. */
    public void exitApplication()
    {
        if (dialogs.confirmsLeavingScripts())
        {
            projectLifecycle.leaveProject(this::exit);
        }
    }

    private void exit()
    {
        saveSettings();
        GuiPluginManager.getInstance().shutdown();
        layoutController.closeTornOut();
        dispose();
        System.exit(0);
    }

    private void saveSettings()
    {
        Settings settings = Settings.getInstance();
        boolean maximized = (getExtendedState() & JFrame.MAXIMIZED_BOTH) == JFrame.MAXIMIZED_BOTH;
        settings.setWindowMaximized(maximized);
        if (!maximized)
        {
            settings.setWindowBounds(getBounds());
        }
        layoutController.saveLayout();
        settings.setFontSize(editorPanel.getFontSize());
        settings.setWordWrapEnabled(editorPanel.isWordWrap());
    }

    /**
     * Names the way the class in front is shown in the status bar and the toolbar.
     *
     * @param mode the view mode
     */
    public void showViewMode(ViewMode mode)
    {
        statusBar.setMode(mode.getDisplayName());
        if (toolbar != null)
        {
            toolbar.showViewMode(mode);
        }
    }

    /** Shows the navigator, or flips it between put away and open. */
    public void toggleNavigatorPanel()
    {
        layoutController.toggleNavigatorPanel();
    }

    /** Shows the tool windows, or flips them between put away and open. */
    public void togglePropertiesPanel()
    {
        layoutController.toggle(Stacks.TOOLS);
    }

    /** Turns rearrange mode on or off. */
    public void toggleRearranging()
    {
        if (rearrange.isRearranging())
        {
            rearrange.end();
        }
        else
        {
            rearrange.begin();
        }
    }

    /**
     * Draws an arrangement in place of the current one.
     *
     * @param arrangement the arrangement to draw
     */
    public void applyLayout(Arrangement arrangement)
    {
        layoutController.show(arrangement);
    }

    /**
     * Shows an information message.
     *
     * @param message the text
     */
    public void showInfo(String message)
    {
        JOptionPane.showMessageDialog(this, message, "Information", JOptionPane.INFORMATION_MESSAGE);
    }

    /**
     * Shows a warning message.
     *
     * @param message the text
     */
    public void showWarning(String message)
    {
        JOptionPane.showMessageDialog(this, message, "Warning", JOptionPane.WARNING_MESSAGE);
    }

    /**
     * Shows an error message.
     *
     * @param message the text
     */
    public void showError(String message)
    {
        JOptionPane.showMessageDialog(this, message, "Error", JOptionPane.ERROR_MESSAGE);
    }
}
