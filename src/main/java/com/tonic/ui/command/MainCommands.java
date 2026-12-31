package com.tonic.ui.command;

import java.util.function.Consumer;
import com.tonic.model.Symbol;
import com.tonic.model.Bookmark;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.gui.GuiPluginManager;
import com.tonic.plugin.gui.PluginManagerDialog;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectService;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.ui.KeyboardShortcutsView;
import com.tonic.ui.MainFrame;
import com.tonic.ui.bottom.BottomPanel;
import com.tonic.ui.bottom.NoteCommands;
import com.tonic.ui.debug.DebugCommands;
import com.tonic.ui.dialog.DialogManager;
import com.tonic.ui.editor.EditorPanel;
import com.tonic.ui.editor.TextSettings;
import com.tonic.ui.editor.ViewMode;
import com.tonic.ui.file.ClassExports;
import com.tonic.ui.file.ProjectLifecycle;
import com.tonic.ui.layout.Presets;
import com.tonic.service.live.LiveAttachService;
import com.tonic.ui.live.LiveTools;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.transform.SsaTransform;
import com.tonic.ui.transform.StackFrames;
import com.tonic.ui.util.RecentFilesManager;
import com.tonic.ui.vm.VmCommands;
import com.tonic.util.Settings;
import lombok.AccessLevel;
import lombok.Getter;

import javax.swing.KeyStroke;
import java.awt.Toolkit;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The commands of the main window, menu by menu. A new one is added here and nowhere else; the getters give those that have a button too. */
@Getter
public final class MainCommands
{
    private static final int CTRL = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    private static final int SHIFT = InputEvent.SHIFT_DOWN_MASK;
    private static final int ALT = InputEvent.ALT_DOWN_MASK;
    private static final KeyStroke REOPEN = KeyStroke.getKeyStroke(KeyEvent.VK_O, CTRL | SHIFT);

    @Getter(AccessLevel.NONE)
    private final MainFrame window;
    private final CommandList list;
    private final Map<ViewMode, Command> views = new EnumMap<>(ViewMode.class);
    @Getter(AccessLevel.NONE)
    private String menu;
    @Getter(AccessLevel.NONE)
    private int group;

    private Command openFile;
    private Command exportClass;
    private Command findInProject;
    private Command back;
    private Command forward;
    private Command hideAnnotations;
    private Command addBookmark;
    private Command addComment;
    private Command bookmarks;
    private Command comments;
    private Command console;
    private Command debugger;
    private Command history;
    private Command refresh;
    private Command runAnalysis;
    private Command analyzeCode;
    private Command transforms;
    private Command debugMethod;
    private Command scratchPad;

    /**
     * Adds the commands to a list.
     *
     * @param window the window they act on
     * @param list the empty list
     */
    public MainCommands(MainFrame window, CommandList list)
    {
        this.window = window;
        this.list = list;
        addFileMenu();
        addEditMenu();
        addViewMenu();
        addNavigateMenu();
        addAnalysisMenu();
        addTransformMenu();
        addVmMenu();
        addDebugMenu();
        addAttachMenu();
        addPluginsMenu();
        addHelpMenu();
        RecentFilesManager.getInstance().addListener(files -> list.contentChanged());
    }

    private void addFileMenu()
    {
        ProjectLifecycle project = window.getProjectLifecycle();
        ClassExports exports = window.getClassExports();
        begin("File", KeyEvent.VK_F);
        openFile = add(command("Open JAR/Class...").icon("open").key(key(KeyEvent.VK_O, CTRL)).action(project::showOpenDialog));
        add(command("Open Project...").action(project::showOpenProjectDialog));
        add(command("Open Recent").key(REOPEN).choices(this::createRecentFiles).obstacle(MainCommands::missingRecentFile).action(() -> project.openFile(RecentFilesManager.getInstance().getMostRecent().getAbsolutePath())));
        line();
        add(inProject("Save Project").icon("save").key(key(KeyEvent.VK_S, CTRL)).action(project::saveProject));
        add(inProject("Save Project As...").key(key(KeyEvent.VK_S, CTRL | SHIFT)).action(project::saveProjectAs));
        add(inProject("Libraries...").action(window.getDialogs()::showLibraries));
        line();
        exportClass = add(inClass("Export Class...").icon("save").key(key(KeyEvent.VK_E, CTRL | ALT)).action(exports::exportCurrentClass));
        add(inProject("Export All Classes...").action(exports::exportAllClasses));
        add(inProject("Export Sources to Folder...").description("Write the source of every class to a folder, laid out by package").action(exports::exportSourcesToFolder));
        add(inProject("Export Sources as Zip...").description("Write the source of every class to a zip, laid out by package").action(exports::exportSourcesAsZip));
        add(inProject("Export as JAR...").icon("package").key(key(KeyEvent.VK_J, CTRL | SHIFT)).action(exports::exportAsJar));
        line();
        add(inProject("Import Mappings...").description("Give classes, methods and fields the names a ProGuard, Tiny v2 or SRG file has for them").action(window.getMappingActions()::importMappings));
        add(inProject("Export Mappings...").description("Write what was renamed in this project to a ProGuard, Tiny v2 or SRG file").action(window.getMappingActions()::exportMappings));
        line();
        add(inClass("Close Tab").key(key(KeyEvent.VK_W, CTRL)).action(window.getEditorPanel()::askToCloseCurrentTab));
        add(inProject("Close Project").icon("close").key(key(KeyEvent.VK_W, CTRL | SHIFT)).action(project::closeProject));
        line();
        add(command("Exit").key(key(KeyEvent.VK_Q, CTRL)).action(window::exitApplication));
    }

    private static String missingRecentFile()
    {
        return RecentFilesManager.getInstance().getMostRecent() == null ? "There are no recent files." : null;
    }

    private List<Command> createRecentFiles()
    {
        List<Command> choices = new ArrayList<>();
        for (File file : RecentFilesManager.getInstance().getRecentFiles())
        {
            Command.CommandBuilder choice = command((choices.size() + 1) + ". " + file.getName()).menu("Open Recent").description(file.getAbsolutePath()).action(() -> window.getProjectLifecycle().openFile(file.getAbsolutePath()));
            choices.add(choices.isEmpty() ? choice.key(REOPEN).build() : choice.build());
        }
        choices.add(command("Clear Recent Files").menu("Open Recent").group(-1).action(RecentFilesManager.getInstance()::clear).build());
        return choices;
    }

    private void addEditMenu()
    {
        EditorPanel editor = window.getEditorPanel();
        NoteCommands notes = window.getNoteCommands();
        begin("Edit", KeyEvent.VK_E);
        add(inClass("Copy").icon("copy").key(key(KeyEvent.VK_C, CTRL)).action(editor::copySelection));
        line();
        add(inClass("Find...").icon("search").key(key(KeyEvent.VK_F, CTRL)).action(editor::showFindDialog));
        findInProject = add(inProject("Find in Project...").key(key(KeyEvent.VK_F, CTRL | SHIFT)).action(window.getDialogs()::showFindInProjectDialog));
        line();
        addBookmark = add(inClass("Add Bookmark...").icon("bookmark").key(key(KeyEvent.VK_B, CTRL)).action(notes::addBookmark));
        addComment = add(inClass("Add Comment...").icon("comment").key(key(KeyEvent.VK_SEMICOLON, CTRL)).action(notes::addComment));
        line();
        add(command("Preferences...").icon("settings").key(key(KeyEvent.VK_COMMA, CTRL)).action(window.getDialogs()::showPreferencesDialog));
    }

    private void addViewMenu()
    {
        TextSettings text = window.getTextSettings();
        BottomPanel tabs = window.getSidePanel();
        begin("View", KeyEvent.VK_V);
        views.put(ViewMode.SOURCE, add(viewIn(ViewMode.SOURCE).icon("source").key(key(KeyEvent.VK_F5, 0))));
        views.put(ViewMode.BYTECODE, add(viewIn(ViewMode.BYTECODE).icon("bytecode").key(key(KeyEvent.VK_F6, 0))));
        views.put(ViewMode.IR, add(viewIn(ViewMode.IR).icon("ir").key(key(KeyEvent.VK_F7, 0))));
        views.put(ViewMode.HEX, add(viewIn(ViewMode.HEX).icon("hex").key(key(KeyEvent.VK_F8, 0))));
        views.put(ViewMode.CALLGRAPH, add(viewIn(ViewMode.CALLGRAPH).icon("callgraph").key(key(KeyEvent.VK_G, CTRL | SHIFT))));
        add(command("Other Views").obstacle(this::missingClass).choices(this::createOtherViews));
        line();
        add(command("Word Wrap").key(key(KeyEvent.VK_Z, ALT)).chosen(window.getEditorPanel()::isWordWrap).action(text::toggleWordWrap));
        add(command("Usage Counts").chosen(Settings.getInstance()::isUsageLensEnabled).action(text::toggleUsageCounts));
        hideAnnotations = add(command("Hide Annotations").icon("annotation").chosen(window.getEditorPanel()::isOmitAnnotations).action(text::toggleAnnotations));
        line();
        add(command("Navigator Panel").key(key(KeyEvent.VK_1, CTRL)).action(window::toggleNavigatorPanel));
        add(command("Tool Windows").key(key(KeyEvent.VK_2, CTRL)).action(window::togglePropertiesPanel));
        console = add(command("Console").icon("console").key(key(KeyEvent.VK_3, CTRL)).action(tabs::toggleConsoleTab));
        debugger = add(command("Debugger").icon("debug").action(tabs::toggleDebuggerTab));
        history = add(command("Local History").icon("undo").action(tabs::toggleLocalHistoryTab));
        bookmarks = add(inProject("Bookmarks").icon("bookmark").key(key(KeyEvent.VK_B, CTRL | SHIFT)).action(tabs::toggleBookmarksTab));
        comments = add(inProject("Comments").icon("comment").action(tabs::toggleCommentsTab));
        line();
        add(command("Rearrange Layout").key(key(KeyEvent.VK_L, CTRL | SHIFT)).action(window::toggleRearranging));
        add(command("Reset Layout").action(() -> window.applyLayout(Presets.shipped())));
        line();
        add(command("Increase Font Size").icon("zoom_in").key(key(KeyEvent.VK_EQUALS, CTRL)).key(key(KeyEvent.VK_PLUS, CTRL)).key(key(KeyEvent.VK_ADD, CTRL)).action(text::increaseFontSize));
        add(command("Decrease Font Size").icon("zoom_out").key(key(KeyEvent.VK_MINUS, CTRL)).key(key(KeyEvent.VK_SUBTRACT, CTRL)).action(text::decreaseFontSize));
        add(command("Reset Font Size").key(key(KeyEvent.VK_0, CTRL)).action(text::resetFontSize));
        line();
        add(command("Commands...").key(key(KeyEvent.VK_P, CTRL | SHIFT)).description("Find a command by its name").action(() -> CommandPalette.open(window, list)));
        refresh = add(inProject("Refresh").icon("refresh").description("Decompile every class again from its bytecode").key(key(KeyEvent.VK_F5, CTRL)).action(window.getProjectViews()::refresh));
    }

    private Command.CommandBuilder viewIn(ViewMode mode)
    {
        return inClass(mode.getDisplayName() + " View").description(mode.getDescription()).shown(() -> !mode.isLive() || isAttached()).action(() -> window.getEditorPanel().setViewMode(mode));
    }

    private List<Command> createOtherViews()
    {
        return Stream.of(ViewMode.values()).filter(mode -> !views.containsKey(mode)).map(mode -> viewIn(mode).menu("View").build()).collect(Collectors.toList());
    }

    /**
     * Names the key that shows a class in a way.
     *
     * @param mode the way
     * @return the name of the key, or null when there is none
     */
    public String getKeyName(ViewMode mode)
    {
        return views.containsKey(mode) ? KeyNames.of(views.get(mode).getKey()) : null;
    }

    private void addNavigateMenu()
    {
        begin("Navigate", KeyEvent.VK_N);
        back = add(command("Back").icon("back").key(key(KeyEvent.VK_LEFT, ALT)).action(window.getNavigation()::back));
        forward = add(command("Forward").icon("forward").key(key(KeyEvent.VK_RIGHT, ALT)).action(window.getNavigation()::forward));
        line();
        add(inProject("Go to Class").icon("class").key(key(KeyEvent.VK_G, CTRL)).action(window.getNavigatorPanel()::focusSearchField));
        add(inClass("Go to Line...").key(key(KeyEvent.VK_L, CTRL)).action(window.getEditorPanel()::showGoToLineDialog));
        line();
        add(inClass("Type Hierarchy").icon("class").key(key(KeyEvent.VK_H, CTRL)).description("Show what the class at the caret extends and implements, and what extends and implements it").action(() -> atCaret(symbol -> window.getHierarchyActions().showTypes(symbol.getClassName()))));
        add(inClass("Go to Implementation").key(key(KeyEvent.VK_B, CTRL | ALT)).description("Go to what overrides the method at the caret, or extends or implements the class").action(() -> atCaret(window.getHierarchyActions()::goToImplementation)));
        add(inClass("Go to Super Method").key(key(KeyEvent.VK_U, CTRL)).description("Go to what the method at the caret overrides, or what the class extends and implements").action(() -> atCaret(window.getHierarchyActions()::goToSuper)));
        line();
        add(command("Go to Bookmark").obstacle(MainCommands::missingBookmark).choices(this::createBookmarks));
    }

    private void atCaret(Consumer<Symbol> action)
    {
        window.getEditorPanel().getCurrentTab().findSymbolAtCaret(action);
    }

    private static String missingBookmark()
    {
        return ProjectDatabaseService.getInstance().getAllBookmarks().isEmpty() ? "There are no bookmarks." : null;
    }

    private List<Command> createBookmarks()
    {
        List<Bookmark> all = ProjectDatabaseService.getInstance().getAllBookmarks();
        List<Command> choices = new ArrayList<>();
        for (int slot = 0; slot < Bookmark.SLOTS; slot++)
        {
            int number = slot;
            Bookmark marked = all.stream().filter(bookmark -> bookmark.getSlot() == number).findFirst().orElse(null);
            choices.add(goTo(marked).shown(() -> marked != null).key(key(KeyEvent.VK_0 + slot, ALT)).build());
        }
        all.stream().filter(bookmark -> !bookmark.hasSlot()).forEach(bookmark -> choices.add(goTo(bookmark).build()));
        return choices;
    }

    private Command.CommandBuilder goTo(Bookmark bookmark)
    {
        return command(bookmark == null ? "" : bookmark.getDisplayName()).menu("Go to Bookmark").icon("bookmark").action(() -> window.getNavigation().open(bookmark));
    }

    private void addAnalysisMenu()
    {
        DialogManager dialogs = window.getDialogs();
        begin("Analysis", KeyEvent.VK_A);
        runAnalysis = add(inProject("Run Analysis").icon("analyze").key(key(KeyEvent.VK_F9, 0)).action(dialogs::showAnalysis));
        line();
        add(inProject("Similarity").icon("analyze").action(dialogs::showSimilarityAnalysis));
        add(inProject("Search").icon("search").action(dialogs::showSearchAnalysis));
        add(inProject("Strings").icon("analyze").action(dialogs::showStringsAnalysis));
        analyzeCode = add(inClass("Code Analysis").icon("analyze").key(key(KeyEvent.VK_F10, 0)).description("Simulate the method at the caret, or the whole class").action(dialogs::runCodeAnalysis));
    }

    private void addTransformMenu()
    {
        DialogManager dialogs = window.getDialogs();
        begin("Transform", KeyEvent.VK_T);
        transforms = add(inProject("Apply Transforms...").icon("transform").key(key(KeyEvent.VK_T, CTRL | SHIFT)).action(dialogs::showTransformDialog));
        add(command("Optimize").obstacle(this::missingClass).choices(this::createOptimizations));
        add(inClass("Recompute Stack Frames").action(() -> StackFrames.recompute(window)));
        line();
        add(command("Script Editor...").icon("source").key(key(KeyEvent.VK_S, CTRL | ALT)).action(dialogs::showScriptEditor));
        line();
        add(inProject("String Deobfuscation...").key(key(KeyEvent.VK_D, CTRL | SHIFT)).action(dialogs::showDeobfuscationPanel));
        add(inProject("Deobfuscate Names...").action(dialogs::showDeobfuscateNames));
        add(inProject("Remove Dead Members...").action(dialogs::showRemoveDeadCodeDialog));
        line();
        add(inProject("Create Checkpoint").description("Keep the project as it is now in the local history").action(window.getProjectLifecycle()::createCheckpoint));
    }

    private List<Command> createOptimizations()
    {
        return Stream.of(SsaTransform.CONSTANT_FOLDING, SsaTransform.COPY_PROPAGATION, SsaTransform.DEAD_CODE_ELIMINATION, SsaTransform.STRENGTH_REDUCTION).map(transform -> inClass(transform.getTitle()).menu("Optimize").action(() -> window.getDialogs().showTransform(transform)).build()).collect(Collectors.toList());
    }

    private void addVmMenu()
    {
        VmCommands vm = window.getVmCommands();
        begin("VM", KeyEvent.VK_M);
        add(inProject("VM Console...").icon("console").key(key(KeyEvent.VK_C, CTRL | SHIFT)).action(window.getDialogs()::showVMConsole));
        add(inProject("Execute Method...").icon("run").key(key(KeyEvent.VK_E, CTRL | SHIFT)).action(() -> vm.execute(null, false)));
        line();
        add(command("Heap Forensics...").icon("heap").key(key(KeyEvent.VK_H, CTRL | SHIFT)).action(window.getDialogs()::showHeapForensics));
        line();
        add(inProject("Initialize VM").action(vm::initialize));
        add(command("Reset VM").action(vm::reset));
        add(command("VM Status").icon("info").action(vm::showStatus));
    }

    private void addDebugMenu()
    {
        DebugCommands debug = window.getDebugCommands();
        begin("Debug", KeyEvent.VK_D);
        debugMethod = add(inProject("Debug Method...").icon("debug").key(key(KeyEvent.VK_F11, 0)).action(() -> window.getVmCommands().execute(null, true)));
        add(inProject("Connect Debugger...").description("Connect to a JVM that was started with the option -agentlib:jdwp").action(debug::connect));
        line();
        add(whilePaused("Step Over").key(key(KeyEvent.VK_F8, 0)).action(() -> debug.step(Move.OVER)));
        add(whilePaused("Step Into").key(key(KeyEvent.VK_F7, 0)).action(() -> debug.step(Move.INTO)));
        add(whilePaused("Step Out").key(key(KeyEvent.VK_F8, SHIFT)).action(() -> debug.step(Move.OUT)));
        add(whilePaused("Resume").icon("run").key(key(KeyEvent.VK_F9, 0)).action(debug::resume));
        line();
        add(command("Suspend All Threads on Breakpoint").description("Whether a breakpoint stops the whole program or only the thread that reached it").chosen(Settings.getInstance()::isDebuggerSuspendAll).action(() -> DebugService.getInstance().setSuspendAll(!Settings.getInstance().isDebuggerSuspendAll())));
    }

    private Command.CommandBuilder whilePaused(String name)
    {
        return command(name).overriding(true).obstacle(() -> window.getDebugCommands().isStanding() ? null : "No program is paused.");
    }

    private void addAttachMenu()
    {
        LiveTools live = window.getLiveTools();
        begin("Attach", KeyEvent.VK_C);
        add(command("Attach to Live JVM...").icon("live_attach").action(live::showAttachDialog));
        add(whileAttached("Detach").icon("live_detach").action(live::detach));
        line();
        add(whileAttached("Toggle Method Trace").description("List the calls of the method at the caret with their arguments and results, or stop to").obstacle(this::missingClass).action(() -> atCaret(live.getTraceActions()::toggle)));
        add(whileAttached("Traced Calls").description("Show the calls of the traced methods").action(live::showTrace));
        add(whileAttached("Stop Tracing").description("Trace no method any more").action(live.getTraceActions()::stopAll));
        line();
        add(whileAttached("Find Deadlocks").icon("live_deadlock").action(live::findDeadlocks));
        add(whileAttached("Patch Live Class").icon("live_patch").obstacle(this::missingClass).action(live::patchClass));
        scratchPad = add(whileAttached("Java Scratch Pad...").icon("console").description("Run code in the attached JVM").action(live::showScratchPad));
        add(whileAttached("Add Loaded Classes").description("Add the classes that the JVM has loaded and the project does not have").action(live::addLoadedClasses));
        add(whileAttached("Capture Loading Classes").description("Add classes to the project as the JVM loads them, also those that are generated while it runs. Java does not show hidden classes, such as those of lambdas").chosen(live::isCapturing).action(() -> live.setCapturing(!live.isCapturing())));
    }

    private Command.CommandBuilder whileAttached(String name)
    {
        return command(name).shown(MainCommands::isAttached);
    }

    private void addPluginsMenu()
    {
        begin("Plugins", KeyEvent.VK_P);
        add(command("Manage Plugins...").action(() -> new PluginManagerDialog(window).setVisible(true)));
        add(command("Open Plugins Folder").action(() -> PluginManagerDialog.openPluginsFolder(window)));
        line();
        add(command("Reload All Plugins").action(() -> GuiPluginManager.getInstance().reloadAll(() -> window.getStatusBar().setMessage("Plugins reloaded"))));
    }

    private void addHelpMenu()
    {
        begin("Help", KeyEvent.VK_H);
        add(command("Keyboard Shortcuts").key(key(KeyEvent.VK_F1, 0)).action(() -> window.getEditorPanel().openCustomView("keyboard-shortcuts", "Keyboard Shortcuts", Icons.getIcon("info"), new KeyboardShortcutsView(list))));
        add(command("Check for Updates").action(window.getUpdateManager()::checkNow));
        line();
        add(command("About JStudio").icon("info").action(window.getDialogs()::showAbout));
    }

    private void begin(String name, int mnemonic)
    {
        menu = name;
        list.addMenu(name, mnemonic);
    }

    private void line()
    {
        group++;
    }

    private Command add(Command.CommandBuilder made)
    {
        Command command = made.menu(menu).group(group).build();
        list.add(command);
        return command;
    }

    private static Command.CommandBuilder command(String name)
    {
        return Command.builder().name(name);
    }

    private static Command.CommandBuilder inProject(String name)
    {
        return command(name).obstacle(MainCommands::missingProject);
    }

    private Command.CommandBuilder inClass(String name)
    {
        return command(name).obstacle(this::missingClass);
    }

    private static String missingProject()
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        return project == null ? "Open a project first." : null;
    }

    private String missingClass()
    {
        return window.getEditorPanel().getCurrentClass() == null ? "Open a class first." : null;
    }

    private static boolean isAttached()
    {
        return LiveAttachService.getInstance().isAttached();
    }

    private static KeyStroke key(int code, int held)
    {
        return KeyStroke.getKeyStroke(code, held);
    }
}
