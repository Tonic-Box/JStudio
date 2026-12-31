package com.tonic.ui.editor;

import java.util.function.Predicate;
import java.util.Collection;
import com.tonic.ui.MainFrame;
import com.tonic.ui.editor.resource.ResourceEditorTab;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.Comment;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.ui.layout.Stacks;
import com.tonic.ui.layout.TabLook;
import com.tonic.ui.layout.ViewHost;
import com.tonic.ui.layout.ViewId;
import com.tonic.ui.layout.ViewSpec;
import com.tonic.ui.layout.Views;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.RunnableOverlayIcon;
import com.tonic.util.Settings;
import lombok.Getter;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.JOptionPane;
import java.awt.Component;
import java.awt.KeyboardFocusManager;
import java.awt.event.MouseEvent;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/** The owner of the document tabs: classes, resources and plugin views, and which tab shows what. */
public class EditorPanel
{

    private final MainFrame mainFrame;
    private final SourceActions sourceActions;
    private final TabRegistry registry;
    private ProjectModel projectModel;
    private final WelcomeTab welcomeTab;
    private final TabContextMenu contextMenu;

    private ViewHost host;
    private Component lastUsed;

    @Getter
    private ViewMode viewMode = ViewMode.SOURCE;
    @Getter
    private int fontSize = Settings.getInstance().getFontSize();
    @Getter
    private boolean wordWrap = Settings.getInstance().isWordWrapEnabled();
    private boolean usageLensEnabled = Settings.getInstance().isUsageLensEnabled();
    @Getter
    private boolean omitAnnotations = false;

    /**
     * Creates the editor with its Welcome tab.
     *
     * @param mainFrame the window the Welcome tab acts on
     */
    public EditorPanel(MainFrame mainFrame)
    {
        registry = new TabRegistry();
        contextMenu = new TabContextMenu(registry, this::askToCloseTab, this::closeResourceTab, this::closeCustomView);
        this.mainFrame = mainFrame;
        this.sourceActions = new WindowSourceActions(mainFrame);
        welcomeTab = new WelcomeTab(mainFrame);
        registry.setWelcomeTab(welcomeTab);
    }

    /**
     * Attaches the layout and opens the pinned Welcome tab.
     *
     * @param value the layout the tabs live in
     */
    public void setHost(ViewHost value)
    {
        this.host = value;
        contextMenu.setHost(value);
        value.addListener(new ViewHost.Listener()
        {
            @Override
            public void menuRequested(ViewId view, MouseEvent event)
            {
                contextMenu.showFor(view, event);
            }

            @Override
            public void viewSelected(ViewId view)
            {
                host.bodyOf(view).ifPresent(EditorPanel.this::use);
            }

            @Override
            public void headerPressed(ViewId view, boolean inFront)
            {
                host.bodyOf(view).ifPresent(EditorPanel.this::use);
            }
        });
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("permanentFocusOwner", event -> useAround((Component) event.getNewValue()));
        value.open(new ViewSpec(Views.WELCOME, TabLook.of("Welcome", Icons.getIcon("home")).pinned(), ViewSpec.Kind.DOCUMENT, Stacks.DOCUMENTS, welcomeTab, () ->
        {
        }));
    }

    private void useAround(Component focused)
    {
        Component around = focused;
        while (around != null && registry.classify(around) == TabRegistry.Kind.NONE)
        {
            around = around.getParent();
        }
        if (around != null)
        {
            use(around);
        }
    }

    private void use(Component document)
    {
        if (document != lastUsed && registry.classify(document) != TabRegistry.Kind.NONE)
        {
            lastUsed = document;
            showViewMode();
        }
    }

    private void showViewMode()
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            viewMode = tab.getViewMode();
        }
        mainFrame.showViewMode(viewMode);
    }

    private static Icon classIcon(ClassEntryModel classEntry)
    {
        final Icon icon = Icons.getIcon(classEntry.getIconKey());
        return classEntry.hasMainMethod() ? new RunnableOverlayIcon(icon) : icon;
    }

    /**
     * Brings a class's tab forward as it is, or opens one in the view mode of the tab in use.
     *
     * @param classEntry the class
     */
    public void openClass(ClassEntryModel classEntry)
    {
        EditorTab existingTab = registry.getClassTab(classEntry);
        if (existingTab != null)
        {
            select(existingTab);
            return;
        }
        openClass(classEntry, viewMode);
    }

    /**
     * Opens a class in its tab, or brings its tab forward and switches it to the view mode.
     *
     * @param classEntry the class
     * @param viewMode how to show it
     */
    public void openClass(ClassEntryModel classEntry, ViewMode viewMode)
    {
        String key = classEntry.getClassName();

        EditorTab existingTab = registry.getClassTab(classEntry);
        if (existingTab != null)
        {
            select(existingTab);
            existingTab.setViewMode(viewMode);
            return;
        }

        EditorTab tab = new EditorTab(classEntry, sourceActions);
        tab.setFontSize(fontSize);
        tab.setWordWrap(wordWrap);
        tab.setUsageLensEnabled(usageLensEnabled);
        tab.setOmitAnnotations(omitAnnotations);
        if (projectModel != null)
        {
            tab.setProjectModel(projectModel);
        }
        tab.setViewMode(viewMode);
        tab.setViewModeListener(this::showViewMode);
        registry.putClassTab(key, tab);

        host.open(ViewSpec.document(freeViewFor(key), lookOf(tab), tab).closedBy(() -> askToCloseTab(tab)));
    }

    private static TabLook lookOf(EditorTab tab)
    {
        return TabLook.of(tab.getTitle(), classIcon(tab.getClassEntry())).withTooltip(tab.getTooltip());
    }

    private ViewId freeViewFor(String className)
    {
        ViewId view = ViewId.forClass(className);
        for (int number = 2; host.isOpen(view); number++)
        {
            view = ViewId.forClass(className + "#" + number);
        }
        return view;
    }

    private void select(JComponent body)
    {
        host.viewOf(body).ifPresent(host::select);
        use(body);
    }

    /**
     * Opens a resource in its tab, or brings its tab forward.
     *
     * @param resource the resource
     */
    public void openResource(ResourceEntryModel resource)
    {
        String key = resource.getPath();

        ResourceEditorTab existingTab = registry.getResourceTab(key);
        if (existingTab != null)
        {
            select(existingTab);
            return;
        }

        ResourceEditorTab tab = new ResourceEditorTab(resource);
        tab.setFontSize(fontSize);
        tab.setWordWrap(wordWrap);
        registry.putResourceTab(key, tab);

        host.open(ViewSpec.document(ViewId.forResource(key), TabLook.of(tab.getTitle(), Icons.getIcon(resource.getIconKey())).withTooltip(tab.getTooltip()), tab).closedBy(() -> closeResourceTab(tab)));
    }

    /**
     * Closes a resource tab, showing Welcome when no tab is left.
     *
     * @param tab the tab
     */
    public void closeResourceTab(ResourceEditorTab tab)
    {
        final String path = tab.getResource().getPath();
        if (registry.getResourceTab(path) == null)
        {
            return;
        }
        registry.removeResourceTab(path);
        close(ViewId.forResource(path));
        if (registry.isEmpty())
        {
            showWelcomeTab();
        }
    }

    /**
     * Opens a plugin's document tab, or brings it forward where it is already open.
     *
     * @param id the plugin's id for the view
     * @param title the tab's title
     * @param icon the tab's icon, or null
     * @param view the panel
     */
    public void openCustomView(String id, String title, Icon icon, JComponent view)
    {
        JComponent existing = registry.getCustomView(id);
        if (existing != null)
        {
            select(existing);
            return;
        }

        registry.putCustomView(id, view);
        host.open(ViewSpec.document(ViewId.custom(id), TabLook.of(title, icon).withTooltip(title), view).closedBy(() -> closeCustomView(id)));
    }

    /**
     * Closes a plugin's document tab; an id that is not open is ignored.
     *
     * @param id the plugin's id for the view
     */
    public void closeCustomView(String id)
    {
        JComponent view = registry.getCustomView(id);
        if (view == null)
        {
            return;
        }
        registry.removeCustomView(id);
        close(ViewId.custom(id));
        if (registry.isEmpty())
        {
            showWelcomeTab();
        }
    }

    /** Closes the front class tab, asking first when source was typed in it and not compiled. */
    public void askToCloseCurrentTab()
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            askToCloseTab(tab);
        }
    }

    private void askToCloseTab(EditorTab tab)
    {
        if (!tab.isDirty() || ProjectLifecycle.confirmsDiscarding(mainFrame, List.of(tab.getClassEntry().getSimpleName())))
        {
            closeTab(tab);
        }
    }

    /**
     * Closes a class tab with anything typed in it, showing Welcome when no tab is left.
     *
     * @param tab the tab
     */
    public void closeTab(EditorTab tab)
    {
        if (!registry.removeClassTab(tab))
        {
            return;
        }
        host.viewOf(tab).ifPresent(host::close);
        if (registry.isEmpty())
        {
            showWelcomeTab();
        }
    }

    private void close(ViewId view)
    {
        if (host != null && host.isOpen(view))
        {
            host.close(view);
        }
    }

    /**
     * Closes the tab of a class where it is open.
     *
     * @param className the class's name
     */
    public void closeTabForClass(String className)
    {
        EditorTab tab = registry.getClassTab(className);
        if (tab != null)
        {
            closeTab(tab);
        }
    }

    /**
     * Closes the tab of a resource where it is open.
     *
     * @param path the resource's path
     */
    public void closeTabForResource(String path)
    {
        ResourceEditorTab tab = registry.getResourceTab(path);
        if (tab != null)
        {
            closeResourceTab(tab);
        }
    }

    /** Closes every document tab except Welcome, wherever each has been dragged, with anything typed in them. */
    public void closeAllTabs()
    {
        registry.classTabs().forEach(this::closeTab);
        contextMenu.closeAllTabs();
    }

    /**
     * Names the classes with source that was typed in a tab and not compiled.
     *
     * @return their simple names, empty when there are none
     */
    public List<String> getUncompiledClasses()
    {
        return uncompiled(tab -> true);
    }

    /**
     * Names those of some classes with source that was typed in a tab and not compiled.
     *
     * @param classNames the internal names of the classes
     * @return their simple names, empty when there are none
     */
    public List<String> getUncompiledClasses(Collection<String> classNames)
    {
        return uncompiled(tab -> classNames.contains(tab.getClassEntry().getClassName()));
    }

    private List<String> uncompiled(Predicate<EditorTab> which)
    {
        return registry.classTabs().stream().filter(EditorTab::isDirty).filter(which).map(tab -> tab.getClassEntry().getSimpleName()).sorted().collect(Collectors.toList());
    }

    /**
     * Follows a change of the project: closes the tabs of what is gone, gives renamed classes' tabs their new names and shows affected classes again.
     *
     * @param change what was changed
     */
    public void showChange(ProjectChange change)
    {
        change.getRemovedClasses().forEach(this::closeTabForClass);
        registry.classesRenamed(change.getRenames().getClasses());
        change.getRemovedResources().forEach(this::closeTabForResource);
        change.getAddedResources().forEach(this::replaceTabForResource);
        for (EditorTab tab : registry.classTabs())
        {
            if (change.affects(tab.getClassEntry().getClassName()))
            {
                tab.showChange();
                host.viewOf(tab).ifPresent(view -> host.relook(view, lookOf(tab)));
            }
        }
    }

    private void replaceTabForResource(String path)
    {
        ResourceEditorTab shown = registry.getResourceTab(path);
        ResourceEntryModel now = projectModel.getResource(path);
        if (shown != null && now != null && shown.getResource() != now)
        {
            closeResourceTab(shown);
            openResource(now);
        }
    }

    /**
     * Finds the class tab last used, wherever it has been dragged, as long as it is still in front of its pane.
     *
     * @return the tab, or null where the document last used is not a class or nothing is open
     */
    public EditorTab getCurrentTab()
    {
        if (host == null)
        {
            return null;
        }
        Component current = isInFront(lastUsed) ? lastUsed : host.frontOf(Stacks.DOCUMENTS).flatMap(host::bodyOf).orElse(null);
        return current instanceof EditorTab ? (EditorTab) current : null;
    }

    private boolean isInFront(Component document)
    {
        if (!(document instanceof JComponent))
        {
            return false;
        }
        Optional<ViewId> view = host.viewOf((JComponent) document);
        return view.isPresent() && view.equals(view.flatMap(host::stackOf).flatMap(host::frontOf));
    }

    /**
     * Finds the class in the front class tab.
     *
     * @return the class, or null where no class tab is in front
     */
    public ClassEntryModel getCurrentClass()
    {
        EditorTab tab = getCurrentTab();
        return tab != null ? tab.getClassEntry() : null;
    }

    /**
     * Switches the class tab in use to a view mode, which is also the one classes opened next start in.
     *
     * @param mode the view mode
     */
    public void setViewMode(ViewMode mode)
    {
        viewMode = mode;
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            tab.setViewMode(mode);
        }
        mainFrame.showViewMode(mode);
    }

    /** Switches every tab that shows the attached JVM back to source, for use once it is detached. */
    public void leaveLiveViews()
    {
        if (viewMode.isLive())
        {
            setViewMode(ViewMode.SOURCE);
        }
        registry.classTabs().stream().filter(tab -> tab.getViewMode().isLive()).forEach(tab -> tab.setViewMode(ViewMode.SOURCE));
    }

    /**
     * Sets whether decompiled output omits annotations, in open tabs and tabs opened later.
     *
     * @param omit true to omit annotations
     */
    public void setOmitAnnotations(boolean omit)
    {
        this.omitAnnotations = omit;
        for (EditorTab tab : registry.classTabs())
        {
            tab.setOmitAnnotations(omit);
        }
    }

    /**
     * Turns usage-count lenses on or off, in open tabs and tabs opened later.
     *
     * @param enabled true to show the lenses
     */
    public void setUsageLensEnabled(boolean enabled)
    {
        this.usageLensEnabled = enabled;
        for (EditorTab tab : registry.classTabs())
        {
            tab.setUsageLensEnabled(enabled);
        }
    }

    /** Reloads every open class tab from the current bytecode, dropping stale decompilation. */
    public void reloadAllTabs()
    {
        for (EditorTab tab : registry.classTabs())
        {
            tab.reload();
        }
    }

    /** Copies the selection in the front class tab. */
    public void copySelection()
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            tab.copySelection();
        }
    }

    /** Shows the find dialog for the front class tab. */
    public void showFindDialog()
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            tab.showFindDialog();
        }
    }

    /** Asks for a line number and moves the front class tab to it; input that is not a number is ignored. */
    public void showGoToLineDialog()
    {
        EditorTab tab = getCurrentTab();
        if (tab == null) return;

        String input = JOptionPane.showInputDialog(tab, "Go to line:", "Go to Line", JOptionPane.PLAIN_MESSAGE);
        if (input != null && !input.isEmpty())
        {
            try
            {
                int line = Integer.parseInt(input.trim());
                tab.goToLine(line);
            }
            catch (NumberFormatException ignored)
            {
            }
        }
    }

    /**
     * Finds the method at the caret of the front class tab.
     *
     * @return the method, or null where there is none
     */
    public MethodEntryModel getCurrentMethod()
    {
        EditorTab tab = getCurrentTab();
        return tab != null ? tab.getCurrentMethod() : null;
    }

    /**
     * Reads the selection in the front class tab.
     *
     * @return the selected text, or null where no class tab is in front
     */
    public String getSelectedText()
    {
        EditorTab tab = getCurrentTab();
        return tab != null ? tab.getSelectedText() : null;
    }

    /**
     * Scrolls the front class tab to a method.
     *
     * @param method the method
     */
    public void scrollToMethod(MethodEntryModel method)
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            tab.scrollToMethod(method);
        }
    }

    /**
     * Scrolls the front class tab to a field.
     *
     * @param field the field
     */
    public void scrollToField(FieldEntryModel field)
    {
        EditorTab tab = getCurrentTab();
        if (tab != null)
        {
            tab.scrollToField(field);
        }
    }

    /**
     * Shows the line a comment is on in the source of the class tab in front.
     *
     * @param comment a comment on that class
     */
    public void showComment(Comment comment)
    {
        EditorTab tab = getCurrentTab();
        if (tab != null && comment.getLineNumber() > 0)
        {
            tab.showComment(comment);
        }
    }

    /**
     * Moves the front class tab to a line and highlights it; lines below 1 are ignored.
     *
     * @param line the line number, from 1
     */
    public void goToLineAndHighlight(int line)
    {
        EditorTab tab = getCurrentTab();
        if (tab != null && line > 0)
        {
            tab.highlightLine(line);
        }
    }

    /**
     * Sets the font size of open tabs and tabs opened later.
     *
     * @param size the font size in points
     */
    public void setFontSize(int size)
    {
        this.fontSize = size;
        registry.classTabs().forEach(tab -> tab.setFontSize(size));
        registry.resourceTabs().forEach(tab -> tab.setFontSize(size));
    }

    /**
     * Turns word wrap on or off, in open tabs and tabs opened later.
     *
     * @param enabled true to wrap
     */
    public void setWordWrap(boolean enabled)
    {
        this.wordWrap = enabled;
        registry.classTabs().forEach(tab -> tab.setWordWrap(enabled));
        registry.resourceTabs().forEach(tab -> tab.setWordWrap(enabled));
    }

    /**
     * Sets the project that open tabs and the Welcome tab navigate within.
     *
     * @param projectModel the project
     */
    public void setProjectModel(ProjectModel projectModel)
    {
        this.projectModel = projectModel;
        for (EditorTab tab : registry.classTabs())
        {
            tab.setProjectModel(projectModel);
        }
        if (welcomeTab != null)
        {
            welcomeTab.setProjectModel(projectModel);
        }
    }

    /** Refreshes the Welcome tab after classes are loaded. */
    public void refreshWelcomeTab()
    {
        if (welcomeTab != null)
        {
            welcomeTab.refresh();
        }
    }

    /** Brings the Welcome tab forward. */
    public void showWelcomeTab()
    {
        if (host != null)
        {
            select(welcomeTab);
        }
    }

    /**
     * Opens a class in bytecode view and highlights an instruction.
     *
     * @param classEntry the class containing the method
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param pc the bytecode offset
     * @return true where the instruction was found
     */
    public boolean navigateToPC(ClassEntryModel classEntry, String methodName, String methodDesc, int pc)
    {
        openClass(classEntry, ViewMode.BYTECODE);

        EditorTab tab = registry.getClassTab(classEntry);
        if (tab != null)
        {
            return tab.navigateToPC(methodName, methodDesc, pc);
        }
        return false;
    }

    /**
     * Shows an instruction in a tab that shows its class, or in a new one. A tab keeps its view, and the keyboard stays where it is.
     *
     * @param classEntry the class that has the instruction
     * @param place the instruction
     */
    public void showPlace(ClassEntryModel classEntry, CodePlace place)
    {
        EditorTab front = getCurrentTab();
        if (front == null || !front.shows(classEntry.getClassName()))
        {
            openClass(classEntry);
            front = registry.getClassTab(classEntry);
        }
        front.showPlace(place);
    }

    /**
     * Opens a class in source view at the statement for a bytecode offset, selecting a token on that line.
     *
     * @param classEntry the class containing the method
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param pc the bytecode offset
     * @param selectToken the text to select on the line, such as a referenced member's name
     * @return true where the statement was found
     */
    public boolean navigateToSourceOffset(ClassEntryModel classEntry, String methodName, String methodDesc, int pc, String selectToken)
    {
        openClass(classEntry, ViewMode.SOURCE);

        EditorTab tab = registry.getClassTab(classEntry);
        if (tab != null)
        {
            return tab.navigateToSourceOffset(methodName, methodDesc, pc, selectToken);
        }
        return false;
    }

    /**
     * Opens a class in a view mode and scrolls to a method.
     *
     * @param classEntry the class containing the method
     * @param methodName the method's name
     * @param methodDesc the method's descriptor, or null to match by name
     * @param viewMode how to show the class
     * @return true where the method was found
     */
    public boolean navigateToMethod(ClassEntryModel classEntry, String methodName, String methodDesc, ViewMode viewMode)
    {
        openClass(classEntry, viewMode);
        return registry.getClassTab(classEntry).navigateToMethod(methodName, methodDesc);
    }

    /**
     * Opens a class, or brings its tab forward as it is, and scrolls to a method.
     *
     * @param classEntry the class containing the method
     * @param methodName the method's name
     * @param methodDesc the method's descriptor, or null to match by name
     * @return true where the method was found
     */
    public boolean navigateToMethod(ClassEntryModel classEntry, String methodName, String methodDesc)
    {
        openClass(classEntry);
        return registry.getClassTab(classEntry).navigateToMethod(methodName, methodDesc);
    }
}
