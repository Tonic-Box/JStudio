package com.tonic.ui;

import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.event.events.MethodSelectedEvent;
import com.tonic.event.events.ProjectChangedEvent;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.event.events.ResourceSelectedEvent;
import com.tonic.event.events.ScriptConsoleEvent;
import com.tonic.event.events.ScriptWrittenEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.BreakpointService;
import com.tonic.ui.bottom.BottomPanel;
import com.tonic.ui.dialog.DialogManager;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.ui.navigator.NavigatorPanel;

import javax.swing.SwingUtilities;
import java.util.List;

/** Keeps what the window shows in step with the project, and opens what other parts ask for. */
public final class ProjectViews
{
    private final MainFrame window;
    private final NavigatorPanel navigator;
    private final EditorPanel editor;
    private final BottomPanel bottom;
    private final DialogManager dialogs;
    private final Navigation navigation;

    ProjectViews(MainFrame window)
    {
        this.window = window;
        this.navigator = window.getNavigatorPanel();
        this.editor = window.getEditorPanel();
        this.bottom = window.getSidePanel();
        this.dialogs = window.getDialogs();
        this.navigation = window.getNavigation();
    }

    void listen()
    {
        EventBus events = EventBus.getInstance();
        events.register(ProjectLoadedEvent.class, event -> showProject(event.getProject()));
        events.register(ProjectChangedEvent.class, event -> showChange(event.getProject(), event.getChange()));
        events.register(ClassSelectedEvent.class, this::openClass);
        events.register(MethodSelectedEvent.class, event -> SwingUtilities.invokeLater(() -> editor.scrollToMethod(event.getMethodEntry())));
        events.register(ResourceSelectedEvent.class, event -> editor.openResource(event.getResource()));
        events.register(FindUsagesEvent.class, bottom::openFindUsagesTab);
        events.register(ScriptConsoleEvent.class, bottom::showScriptEvent);
        events.register(ScriptWrittenEvent.class, event -> SwingUtilities.invokeLater(() -> dialogs.showScript(event.getScriptName())));
    }

    private void showProject(ProjectModel project)
    {
        close();
        bottom.setProject(project);
        navigator.loadProject(project);
        editor.setProjectModel(project);
        editor.refreshWelcomeTab();
        window.getProjectLifecycle().updateTitle();
    }

    /** Empties the window after the project was closed. */
    public void showNoProject()
    {
        close();
        bottom.setProject(null);
        navigator.clear();
        editor.setProjectModel(null);
        editor.refreshWelcomeTab();
    }

    private void close()
    {
        editor.closeAllTabs();
        bottom.closeAllTabs();
        navigation.clear();
        dialogs.projectReplaced(ProjectService.getInstance().getCurrentProject());
        window.getStatusBar().setPosition("Ready");
    }

    private void showChange(ProjectModel project, ProjectChange change)
    {
        if (project != ProjectService.getInstance().getCurrentProject())
        {
            return;
        }
        ProjectDatabaseService.getInstance().follow(project, change.getRenames());
        BreakpointService.getInstance().follow(project, change);
        navigation.forget(change.getRemovedClasses());
        editor.showChange(change);
        ClassEntryModel current = editor.getCurrentClass();
        if (current != null)
        {
            window.getStatusBar().setPosition(current.getClassName());
        }
        navigator.refresh();
        editor.refreshWelcomeTab();
        dialogs.showChange(project, change);
        window.getProjectLifecycle().updateTitle();
    }

    private void openClass(ClassSelectedEvent event)
    {
        navigation.open(event.getClassEntry());
        if (event.getHighlightLine() > 0)
        {
            SwingUtilities.invokeLater(() -> editor.goToLineAndHighlight(event.getHighlightLine()));
        }
    }

    /** Decompiles every class again from its bytecode, asking first where typed source would be lost. */
    public void refresh()
    {
        List<String> typed = editor.getUncompiledClasses();
        if (!typed.isEmpty() && !ProjectLifecycle.confirmsDiscarding(window, typed))
        {
            return;
        }
        ProjectService.getInstance().getCurrentProject().invalidateAllSources();
        editor.reloadAllTabs();
        navigator.refresh();
        editor.refreshWelcomeTab();
        window.getStatusBar().setMessage("Decompiling every class again from its bytecode");
    }
}
