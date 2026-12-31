package com.tonic.ui.editor.source;

import java.util.function.Consumer;
import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.ui.core.component.LoadingOverlay;
import com.tonic.ui.core.component.Showing;
import com.tonic.ui.editor.SearchPanel;
import com.tonic.ui.editor.view.EditorView;
import com.tonic.ui.editor.SourceActions;
import com.tonic.model.Bookmark;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberLines;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.debug.BreakpointGutterController;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ClassSources;
import com.tonic.service.LocalVariableRenamer;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.service.ProjectEdits;
import com.tonic.ui.dialog.RenameLocalDialog;
import com.tonic.model.Comment;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.task.BackgroundEdit;
import com.tonic.service.history.LineDiff;
import com.tonic.service.live.LiveAttachService;
import com.tonic.ui.live.MethodBodyDiff;
import com.tonic.ui.theme.*;

import lombok.AllArgsConstructor;
import lombok.Getter;
import com.tonic.ui.editor.view.CodeArea;
import com.tonic.ui.editor.view.TextDocuments;
import com.tonic.util.Failures;
import org.fife.ui.rsyntaxtextarea.ErrorStrip;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rtextarea.RTextScrollPane;
import org.fife.ui.rtextarea.SearchContext;
import org.fife.ui.rtextarea.SearchEngine;

import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.SwingUtilities;

/**
 * Source code view using RSyntaxTextArea for Java syntax highlighting.
 */
public class SourceCodeView extends JPanel implements EditorView
{

    private static final int HINT_SCROLL_PADDING = 16;
    private static final int FOLDABLE_LENGTH = 100_000;

    private final ClassEntryModel classEntry;
    private final SourceActions actions;
    private final RSyntaxTextArea textArea;
    private final RTextScrollPane scrollPane;
    private final SearchPanel searchPanel;
    private ProjectModel projectModel;

    private boolean omitAnnotations = false;
    private final SourceLineHighlighter lineHighlighter;
    private final CommentGutterController commentGutter;
    private final RunGutterController runGutter;
    private final SourceCodeLines codeLines;
    private final BreakpointGutterController breakpointGutter;
    private final RuntimeHintController runtimeHints;
    private final LoadingOverlay loadingOverlay;
    private Runnable pendingNavigation;
    private IntConsumer onLineActivated;

    private final UsageLensController usageLens;
    private final SourceNavigator navigator;

    private final FloatingCompileToolbar compileToolbar;
    private final SourceCompilerParser compilerParser;

    /** What the view shows, before any typing, or null while it shows nothing. */
    private ShownSource shown;

    /** The version of the class's source that is shown. */
    private int shownVersion;

    /** What the last compile in this view made of the class, until the view was told of that change. */
    private volatile ClassFile compiledHere;

    /** Whether the text holds source that was typed and not compiled. */
    @Getter
    private boolean dirty = false;

    /**
     * Creates the view for a class; the source is decompiled on the first refresh.
     *
     * @param classEntry the class to show
     * @param actions what the source has the main window do
     */
    public SourceCodeView(ClassEntryModel classEntry, SourceActions actions)
    {
        this.classEntry = classEntry;
        this.actions = actions;

        Showing.onShown(this, this::refresh);
        setLayout(new BorderLayout());
        setBackground(JStudioTheme.getBgTertiary());

        textArea = new CodeArea()
        {
            @Override
            protected void paintComponent(Graphics g)
            {
                super.paintComponent(g);
                usageLens.paint((Graphics2D) g);
                if (runtimeHints != null)
                {
                    runtimeHints.paint((Graphics2D) g);
                }
            }

            @Override
            public String getToolTipText(MouseEvent e)
            {
                if (runtimeHints != null)
                {
                    String t = runtimeHints.tooltipAt(e.getPoint());
                    if (t != null)
                    {
                        return t;
                    }
                }
                return super.getToolTipText(e);
            }

            @Override
            public void copy()
            {
                copySelection();
            }

            @Override
            public void cut()
            {
                copySelection();
                replaceSelection("");
            }

            @Override
            public Dimension getPreferredSize()
            {
                Dimension d = super.getPreferredSize();
                if (runtimeHints != null)
                {
                    int need = runtimeHints.requiredWidth();
                    if (need > 0 && need + HINT_SCROLL_PADDING > d.width)
                    {
                        d.width = need + HINT_SCROLL_PADDING;
                    }
                }
                return d;
            }
        };
        JavaEditorFactory.setUp(textArea);
        lineHighlighter = new SourceLineHighlighter(textArea);

        compilerParser = new SourceCompilerParser(textArea);
        textArea.addParser(compilerParser);

        ErrorStrip errorStrip = new ErrorStrip(textArea);

        scrollPane = JavaEditorFactory.createScrollPane(textArea);
        scrollPane.setIconRowHeaderEnabled(true);
        commentGutter = new CommentGutterController(textArea, scrollPane, classEntry, this::getLines, () -> projectModel);

        runGutter = new RunGutterController(textArea, scrollPane, classEntry, this::getLines, () -> actions.run(classEntry));
        codeLines = new SourceCodeLines(classEntry, this::getLines, () -> projectModel);
        breakpointGutter = new BreakpointGutterController(textArea, scrollPane, codeLines);
        runtimeHints = new RuntimeHintController(textArea, codeLines);
        usageLens = new UsageLensController(textArea, classEntry, () -> dirty ? null : shown, () -> projectModel);
        navigator = new SourceNavigator(this, actions, textArea, classEntry, lineHighlighter, this::getLines, () -> projectModel);

        loadingOverlay = new LoadingOverlay();

        compileToolbar = new FloatingCompileToolbar(this::doRecompile, this::discardChanges);
        compileToolbar.setLineNavigator(line ->
        {
            if (line > 0)
            {
                goToLine(line);
                highlightLine(line - 1);
            }
        });

        JPanel editorPanel = new JPanel(new BorderLayout());
        editorPanel.add(scrollPane, BorderLayout.CENTER);
        editorPanel.add(errorStrip, BorderLayout.LINE_END);

        add(compileToolbar, BorderLayout.NORTH);
        add(loadingOverlay.over(editorPanel), BorderLayout.CENTER);

        searchPanel = new SearchPanel(textArea, scrollPane);
        add(searchPanel, BorderLayout.SOUTH);

        setupDocumentListener();

        setupLineActivation();

        setupContextMenu();
    }

    private void setupDocumentListener()
    {
        textArea.addPropertyChangeListener(RSyntaxTextArea.PARSER_NOTICES_PROPERTY, evt ->
        {
            if (dirty)
            {
                updateToolbarState();
            }
        });
    }

    private DocumentListener sourceListener()
    {
        return new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                onSourceChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
                onSourceChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
            }
        };
    }

    private void onSourceChanged()
    {
        boolean nowDirty = shown != null && !isShownText();

        if (nowDirty != dirty)
        {
            dirty = nowDirty;
            if (dirty)
            {
                compilerParser.setEnabled(true);
                compileToolbar.showModified();
                compileToolbar.setLivePatchMode(LiveAttachService.getInstance().isAttached());
                usageLens.clear();
            }
            else
            {
                compilerParser.setEnabled(false);
                compileToolbar.hideToolbar();
                usageLens.scheduleUpdate();
            }
        }

        if (dirty)
        {
            SwingUtilities.invokeLater(this::updateToolbarState);
        }
    }

    private boolean isShownText()
    {
        return textArea.getDocument().getLength() == shown.getText().length() && textArea.getText().equals(shown.getText());
    }

    /**
     * Tells where the text, as it is now, has what of the class.
     *
     * @return the lines, which are unknown while the view shows nothing
     */
    public MemberLines getLines()
    {
        if (shown == null)
        {
            return MemberLines.UNKNOWN;
        }
        return dirty ? shown.getLines().moved(LineDiff.following(shown.getText(), textArea.getText())) : shown.getLines();
    }

    private void updateToolbarState()
    {
        int errorCount = compilerParser.getErrorCount();
        int warningCount = compilerParser.getWarningCount();
        compileToolbar.showWithErrors(errorCount, warningCount);
    }

    private void doRecompile()
    {
        if (!dirty)
        {
            return;
        }

        ShownSource baseline = shown;
        String typed = textArea.getText();
        compileToolbar.showCompiling();
        SwingWorkers.run(() -> compile(baseline, typed), result -> showResult(baseline, typed, result), failure -> compileToolbar.showWithErrors(1, 0, List.of(CompilationError.error(1, 1, 0, 1, "Compilation failed: " + Failures.describe(failure)))));
    }

    private Compiled compile(ShownSource baseline, String typed)
    {
        String source = baseline.getLiterals().expandAll(typed);
        return ProjectEdits.apply(this, projectModel, "Recompile " + classEntry.getSimpleName(), Snapshot.Trigger.RECOMPILE, project ->
        {
            ClassFile original = project.current(classEntry).getClassFile();
            ClassPool pool = project.getClassPool();
            String className = classEntry.getClassName();
            Map<String, Set<String>> changed = MethodBodyDiff.changes(baseline.getText(), typed, pool, className);
            boolean detected = !changed.isEmpty() || !MethodBodyDiff.addedOrRemovedMethods(baseline.getText(), typed, pool, className).isEmpty();
            CompilationResult result = new SourceCompiler().compile(source, original, pool, detected ? changed : null);
            if (!result.isSuccess())
            {
                return new Compiled(result, null, 0);
            }

            compiledHere = result.getCompiledClass();
            result.getNestedClasses().forEach(project::addClass);
            classEntry.updateClassFile(result.getCompiledClass());

            MemberLines lines = baseline.getLines().withoutCode().moved(LineDiff.following(baseline.getText(), typed));
            int version = classEntry.getSourceVersion();
            keep(baseline.edited(typed, lines), version);
            return new Compiled(result, lines, version);
        });
    }

    private void keep(ShownSource typed, int version)
    {
        if (!typed.isWithoutAnnotations())
        {
            classEntry.keepSource(new ClassSource(typed.getLiterals().expand(typed.getText()), typed.getLines()), version);
        }
    }

    private void showResult(ShownSource baseline, String typed, Compiled compiled)
    {
        CompilationResult result = compiled.result;
        if (!result.isSuccess())
        {
            compileToolbar.showWithErrors(result.getErrorCount(), result.getWarningCount(), result.getErrors());
            return;
        }

        shown = baseline.edited(typed, compiled.lines);
        shownVersion = compiled.version;
        dirty = !isShownText();
        commentGutter.keepPlaces();
        locateMembers(result.getCompiledClass());
        if (result.hasWarnings())
        {
            compileToolbar.showWithErrors(0, result.getWarningCount(), result.getErrors());
        }
        else
        {
            compileToolbar.showSuccess(result.getCompilationTimeMs());
        }

        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null)
        {
            livePatch(live, baseline.getText(), typed, result);
        }
        else
        {
            scheduleToolbarHide(1500);
        }
    }

    /** Finds the lines of the compiled bytecode in the typed source, by what the decompiler writes for it. */
    private void locateMembers(ClassFile compiled)
    {
        ShownSource typed = shown;
        SwingWorkers.run(() ->
        {
            ClassSource written = ClassSources.write(compiled, () -> shown != typed);
            return written.getLines().moved(LineDiff.following(ShownSource.of(written, typed.isWithoutAnnotations()).getText(), typed.getText()));
        }, lines ->
        {
            if (shown == typed)
            {
                shown = typed.edited(typed.getText(), lines);
                keep(shown, shownVersion);
                commentGutter.keepPlaces();
                updateGutter();
            }
        }, failure ->
        {
        });
    }

    private void livePatch(LiveProject live, String baselineSource, String editedSource, CompilationResult result)
    {
        String internalName = classEntry.getClassName();
        ClassPool classPool = projectModel.getClassPool();
        Set<String> memberChanges = MethodBodyDiff.addedOrRemovedMethods(baselineSource, editedSource, classPool, internalName);
        if (!memberChanges.isEmpty())
        {
            compileToolbar.showPatchFailed("Live patch can only change method bodies; these methods were added or removed: " + memberChanges);
            return;
        }
        Map<String, Set<String>> changedMethods = MethodBodyDiff.changes(baselineSource, editedSource, classPool, internalName);
        if (changedMethods.values().stream().anyMatch(members -> members.contains("<clinit>()V")))
        {
            compileToolbar.showPatchFailed("Live patch cannot run a changed static initializer again");
            return;
        }
        List<ClassFile> patched = new ArrayList<>(result.getNestedClasses());
        if (patched.isEmpty() || changedMethods.containsKey(internalName))
        {
            patched.add(result.getCompiledClass());
        }
        compileToolbar.showPatching();
        SwingWorkers.run(() -> redefine(live, patched, changedMethods), ignored ->
        {
            compileToolbar.showPatched();
            scheduleToolbarHide(2000);
        }, failure -> compileToolbar.showPatchFailed(Failures.describe(failure)));
    }

    private Void redefine(LiveProject live, List<ClassFile> patched, Map<String, Set<String>> changedMethods) throws IOException
    {
        List<ClassFile> now = live.redefine(patched, changedMethods);
        now.stream().filter(file -> file.getClassName().equals(classEntry.getClassName())).forEach(file -> compiledHere = file);
        ProjectEdits.addArrivals(this, projectModel, now);
        return null;
    }

    private void scheduleToolbarHide(int delayMs)
    {
        javax.swing.Timer hideTimer = new javax.swing.Timer(delayMs, evt ->
        {
            if (!SourceCodeView.this.dirty)
            {
                compileToolbar.hideToolbar();
            }
        });
        hideTimer.setRepeats(false);
        hideTimer.start();
    }

    private void discardChanges()
    {
        if (shown != null)
        {
            dirty = false;
            compileToolbar.hideToolbar();
            load();
        }
    }

    private void setupLineActivation()
    {
        textArea.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getButton() != MouseEvent.BUTTON1 || e.getClickCount() != 2
                        || (e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0
                        || onLineActivated == null)
                {
                    return;
                }
                try
                {
                    int offset = textArea.viewToModel2D(e.getPoint());
                    int line = textArea.getLineOfOffset(offset);
                    if (line >= 0)
                    {
                        onLineActivated.accept(line);
                    }
                }
                catch (BadLocationException ignored)
                {
                }
            }
        });
    }

    private void setupContextMenu()
    {
        textArea.addMouseListener(new MouseAdapter()
        {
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
    }

    /**
     * Enables or disables the usage-count lenses, recomputing or clearing them immediately.
     *
     * @param enabled whether to show the lenses
     */
    public void setUsageLensEnabled(boolean enabled)
    {
        usageLens.setEnabled(enabled);
    }

    private void showContextMenu(MouseEvent e)
    {
        JPopupMenu menu = new JPopupMenu();
        menu.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));

        int clickOffset = textArea.viewToModel2D(e.getPoint());
        int lineNumber = 1;
        try
        {
            lineNumber = textArea.getLineOfOffset(clickOffset) + 1;
        }
        catch (BadLocationException ignored)
        {
        }
        final int line = lineNumber;

        List<JMenuItem> breakpointItems = breakpointGutter.createMenuItems(line);
        if (!breakpointItems.isEmpty())
        {
            breakpointItems.forEach(menu::add);
            menu.addSeparator();
        }

        JMenuItem copyItem = createMenuItem("Copy", Icons.getIcon("copy"));
        copyItem.addActionListener(ev -> copySelection());
        copyItem.setEnabled(textArea.getSelectedText() != null && !textArea.getSelectedText().isEmpty());
        menu.add(copyItem);

        menu.addSeparator();

        JMenuItem gotoItem = createMenuItem("Go to Definition", null);
        gotoItem.addActionListener(ev -> navigator.goToDefinition(clickOffset));
        gotoItem.setEnabled(navigator.identifierAt(clickOffset) != null);
        menu.add(gotoItem);
        JMenuItem implementationItem = createMenuItem("Go to Implementation", null);
        implementationItem.addActionListener(ev -> navigator.find(clickOffset, actions::goToImplementation));
        menu.add(implementationItem);
        JMenuItem hierarchyItem = createMenuItem("Type Hierarchy", null);
        hierarchyItem.addActionListener(ev -> navigator.find(clickOffset, actions::showHierarchy));
        menu.add(hierarchyItem);
        if (LiveAttachService.getInstance().isAttached())
        {
            JMenuItem traceItem = createMenuItem("Toggle Method Trace", null);
            traceItem.addActionListener(ev -> navigator.find(clickOffset, actions::toggleTrace));
            menu.add(traceItem);
        }

        SourceNavigator.Declaration declaration = navigator.declarationAt(line);
        if (declaration != null)
        {
            JMenuItem renameItem = createMenuItem("Rename " + declaration.describe() + "...", null);
            renameItem.addActionListener(ev -> navigator.showRenameDialog(declaration));
            renameItem.setEnabled(!dirty);
            menu.add(renameItem);

            JMenuItem findUsagesItem = createMenuItem("Find Usages of " + declaration.describe(), Icons.getIcon("search"));
            findUsagesItem.addActionListener(ev -> navigator.findUsagesOf(declaration));
            menu.add(findUsagesItem);
        }

        String word = navigator.identifierAt(clickOffset);
        if (word != null && !dirty)
        {
            JMenuItem renameLocal = createMenuItem("Rename Local Variable '" + word + "'...", null);
            renameLocal.setEnabled(false);
            menu.add(renameLocal);
            MemberLines lines = getLines();
            SwingWorkers.run(() -> LocalVariableRenamer.locate(projectModel, classEntry, lines, line, word), target ->
            {
                renameLocal.setEnabled(target != null);
                renameLocal.addActionListener(ev -> renameLocal(target));
            }, failure ->
            {
            });
        }

        menu.addSeparator();

        JMenuItem commentItem = createMenuItem("Add Comment at Line " + line + "...", Icons.getIcon("comment"));
        commentItem.addActionListener(ev -> commentGutter.addCommentAtLine(line));
        menu.add(commentItem);

        int commentsAtLine = commentGutter.countCommentsAtLine(line);
        if (commentsAtLine > 0)
        {
            JMenuItem viewCommentItem = createMenuItem("View Comments at Line " + line + " (" + commentsAtLine + ")", null);
            viewCommentItem.addActionListener(ev -> commentGutter.viewCommentsAtLine(line));
            menu.add(viewCommentItem);
        }

        menu.addSeparator();

        JMenuItem codeAnalysisItem = createMenuItem("Run Code Analysis", Icons.getIcon("analyze"));
        codeAnalysisItem.addActionListener(ev -> actions.analyze());
        menu.add(codeAnalysisItem);

        menu.addSeparator();

        JMenuItem bookmarkItem = createMenuItem("Add Bookmark for This Class...", Icons.getIcon("bookmark"));
        bookmarkItem.addActionListener(ev -> addBookmark());
        menu.add(bookmarkItem);

        menu.show(textArea, e.getX(), e.getY());
    }

    private JMenuItem createMenuItem(String text, Icon icon)
    {
        JMenuItem item = new JMenuItem(text);
        if (icon != null)
        {
            item.setIcon(icon);
        }
        return item;
    }

    private void renameLocal(LocalVariableRenamer.Target target)
    {
        RenameLocalDialog dialog = new RenameLocalDialog(SwingUtilities.getWindowAncestor(this), target.oldName);
        dialog.setVisible(true);
        if (!dialog.isConfirmed())
        {
            return;
        }
        String newName = dialog.getNewName();
        if (newName.equals(target.oldName))
        {
            return;
        }
        if (LocalVariableRenamer.wouldConflict(target, newName))
        {
            JOptionPane.showMessageDialog(this, "A local named '" + newName + "' is already in scope here.", "Rename Conflict", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int caretLine = 0;
        int caretCol = 0;
        try
        {
            int caretOffset = textArea.getCaretPosition();
            caretLine = textArea.getLineOfOffset(caretOffset);
            caretCol = caretOffset - textArea.getLineStartOffset(caretLine);
        }
        catch (BadLocationException ignored)
        {
        }
        Point viewPos = scrollPane.getViewport().getViewPosition();

        int line = caretLine;
        int col = caretCol;
        pendingNavigation = () -> restoreCaretAndScroll(line, col, viewPos);
        BackgroundEdit.start(this, projectModel, "Rename local " + target.oldName, Snapshot.Trigger.RENAME, project ->
        {
            LocalVariableRenamer.rename(project.current(target.owner), target, newName);
            return null;
        }, renamed ->
        {
        }, () -> pendingNavigation = null);
    }

    private void restoreCaretAndScroll(int line, int col, Point viewPos)
    {
        restoreCaret(line, col);
        SwingUtilities.invokeLater(() -> scrollPane.getViewport().setViewPosition(viewPos));
    }

    private void restoreCaret(int line, int col)
    {
        try
        {
            int targetLine = Math.max(0, Math.min(line, textArea.getLineCount() - 1));
            int lineStart = textArea.getLineStartOffset(targetLine);
            int lineEnd = textArea.getLineEndOffset(targetLine);
            textArea.setCaretPosition(Math.min(lineStart + col, Math.max(lineStart, lineEnd - 1)));
        }
        catch (BadLocationException e)
        {
            throw new IllegalStateException(e);
        }
    }

    private void addBookmark()
    {
        String name = JOptionPane.showInputDialog(this, "Bookmark name:", "Add Bookmark", JOptionPane.PLAIN_MESSAGE);
        if (name != null && !name.trim().isEmpty())
        {
            Bookmark bookmark = new Bookmark(classEntry.getClassName(), name.trim());
            ProjectDatabaseService.getInstance().addBookmark(bookmark);
        }
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        commentGutter.attach();
        commentGutter.updateIcons();
        runGutter.attach();
        breakpointGutter.attach();
        runtimeHints.attach();
    }

    @Override
    public void removeNotify()
    {
        runGutter.detach();
        breakpointGutter.detach();
        runtimeHints.detach();
        commentGutter.detach();
        super.removeNotify();
    }

    private void highlightAndScrollToLine(int lineNumber)
    {
        lineHighlighter.highlightAndScrollToLine(lineNumber);
    }

    /**
     * Highlights a line, loading the source first if needed.
     *
     * @param lineNumber the 0-based line
     */
    public void highlightLine(int lineNumber)
    {
        whenShown(() -> lineHighlighter.highlightLine(lineNumber));
    }

    /**
     * Highlights the line a comment is on and scrolls to it, loading the source first if needed.
     *
     * @param comment a comment on the class
     */
    public void showComment(Comment comment)
    {
        whenShown(() -> highlightAndScrollToLine(commentGutter.lineOf(comment) - 1));
    }

    /**
     * Highlights a line in the dual view's link color, for cross-pane linking.
     *
     * @param lineNumber the 0-based line
     */
    public void highlightLinkedLine(int lineNumber)
    {
        lineHighlighter.highlightLinkedLine(lineNumber);
    }

    /** Clear the current line highlight. */
    public void clearHighlight()
    {
        lineHighlighter.clearHighlight();
    }

    /**
     * Sets the listener fired on a plain double-click, which the dual view uses for cross-pane highlighting.
     *
     * @param onLineActivated receives the 0-based line double-clicked
     */
    public void setOnLineActivated(IntConsumer onLineActivated)
    {
        this.onLineActivated = onLineActivated;
    }

    /**
     * Finds the method whose source contains the caret.
     *
     * @return the method, or null where the caret is outside every method
     */
    public MethodEntryModel methodAtCaret()
    {
        SourceNavigator.Declaration declaration = navigator.declarationAt(textArea.getCaretLineNumber() + 1);
        return declaration == null ? null : declaration.method;
    }

    /**
     * Finds what is at the caret.
     *
     * @param found receives the class, method or field that the name at the caret stands for, or else the one the caret is in, on the event thread
     */
    public void findSymbolAtCaret(Consumer<Symbol> found)
    {
        navigator.find(textArea.getCaretPosition(), found);
    }

    /**
     * Scrolls to and highlights a declaration.
     *
     * @param symbol the class, method or field
     * @return true if the source has the declaration
     */
    public boolean showDeclaration(Symbol symbol)
    {
        return navigator.scrollTo(symbol);
    }

    /**
     * Scrolls to and highlights a method's declaration, loading the source first if needed.
     *
     * @param methodName the method name
     * @param methodDesc the method descriptor
     */
    public void scrollToMethodDeclaration(String methodName, String methodDesc)
    {
        whenShown(() -> navigator.scrollToMethodDefinition(methodName, methodDesc));
    }

    /**
     * Scrolls to and highlights a field's declaration, loading the source first if needed.
     *
     * @param field the field
     */
    public void scrollToFieldDeclaration(MemberName field)
    {
        whenShown(() -> navigator.scrollTo(Symbol.of(field)));
    }

    private void whenShown(Runnable navigation)
    {
        refresh();
        if (loadingOverlay.isLoading())
        {
            pendingNavigation = navigation;
        }
        else
        {
            navigation.run();
        }
    }

    /**
     * Sets the project used to resolve navigation into other classes.
     *
     * @param projectModel the open project
     */
    public void setProjectModel(ProjectModel projectModel)
    {
        this.projectModel = projectModel;
    }

    /** Discards the written and typed source and decompiles the class again from its current bytecode. */
    public void reload()
    {
        classEntry.invalidateSource();
        dirty = false;
        showIfOnScreen();
    }

    @Override
    public void showChange()
    {
        ClassFile now = classEntry.getClassFile();
        boolean shownAlready = now == compiledHere;
        compiledHere = null;
        if (shownAlready && !dirty)
        {
            shownVersion = classEntry.getSourceVersion();
            keep(shown, shownVersion);
        }
        showIfOnScreen();
    }

    private void showIfOnScreen()
    {
        loadingOverlay.cancel();
        if (isShowing())
        {
            refresh();
        }
    }

    /** Shows the class's source, decompiling it in the background if it has not been, unless the view shows it already. Typed source stays as it is. */
    public void refresh()
    {
        if (!dirty && !isCurrent() && !loadingOverlay.isBusy())
        {
            load();
        }
    }

    private boolean isCurrent()
    {
        return shown != null && shownVersion == classEntry.getSourceVersion() && shown.isWithoutAnnotations() == omitAnnotations;
    }

    private void load()
    {
        boolean withoutAnnotations = omitAnnotations;
        textArea.setEditable(false);
        loadingOverlay.load("Decompiling " + classEntry.getSimpleName() + "...", load ->
        {
            int version = classEntry.getSourceVersion();
            ClassSource source = load.isRetry() ? ClassSources.ofSlow(classEntry, load::isCancelled) : ClassSources.of(classEntry, load::isCancelled);
            ShownSource next = ShownSource.of(source, withoutAnnotations);
            return new Loaded(next, version, TextDocuments.create(next.getText(), SyntaxConstants.SYNTAX_STYLE_JAVA));
        }, this::show);
    }

    /**
     * Scrolls to the source line of the statement at a bytecode offset and selects a token on it, deferring until an in-flight decompile finishes.
     *
     * @param methodName the method name
     * @param methodDesc the method descriptor
     * @param pc the bytecode offset
     * @param selectToken the text to select on the line
     * @return false when no line map is available for the method, so the caller can fall back to method-level navigation; true when navigated or deferred, a deferred navigation falling back to the method declaration by itself
     */
    public boolean scrollToSourceOffset(String methodName, String methodDesc, int pc, String selectToken)
    {
        refresh();
        if (loadingOverlay.isLoading())
        {
            pendingNavigation = () ->
            {
                if (!applyScrollToSourceOffset(methodName, methodDesc, pc, selectToken))
                {
                    scrollToMethodDeclaration(methodName, methodDesc);
                }
            };
            return true;
        }
        return applyScrollToSourceOffset(methodName, methodDesc, pc, selectToken);
    }

    /**
     * Tells whether the text shows a class.
     *
     * @param className the internal name of the class
     * @return true if it is the class of the view or one declared inside it
     */
    public boolean shows(String className)
    {
        return codeLines.shows(className);
    }

    /**
     * Highlights the line an instruction works for and scrolls to it once the source is shown, or to the method where the line is not known. The keyboard stays with the view that has it.
     *
     * @param place the instruction
     */
    public void showPlace(CodePlace place)
    {
        whenShown(() ->
        {
            int line = codeLines.lineOf(place);
            if (line > 0)
            {
                highlightAndScrollToLine(line - 1);
            }
            else if (place.getMethod().getOwner().equals(classEntry.getClassName()))
            {
                navigator.scrollToMethodDefinition(place.getMethod().getName(), place.getMethod().getDescriptor());
            }
        });
    }

    private boolean applyScrollToSourceOffset(String methodName, String methodDesc, int pc, String selectToken)
    {
        NavigableMap<Integer, Integer> lineMap = pc < 0 ? null : getLines().getCode().get(methodName + methodDesc);
        if (lineMap == null || lineMap.isEmpty())
        {
            return false;
        }
        Map.Entry<Integer, Integer> ceiling = lineMap.ceilingEntry(pc);
        Map.Entry<Integer, Integer> floor = lineMap.floorEntry(pc);
        int primary = ceiling != null ? ceiling.getValue() : floor.getValue();
        int secondary = floor != null ? floor.getValue() : primary;

        int line = lineHighlighter.pickLineContaining(selectToken, primary, secondary);
        if (line < 0)
        {
            line = primary;
        }
        final int target = line;
        SwingUtilities.invokeLater(() ->
        {
            highlightAndScrollToLine(target - 1);
            lineHighlighter.selectTokenOnLine(target - 1, selectToken);
        });
        return true;
    }

    private void show(Loaded loaded)
    {
        int caretLine = textArea.getCaretLineNumber();
        int caretColumn = textArea.getCaretOffsetFromLineStart();
        Point viewPosition = scrollPane.getViewport().getViewPosition();
        boolean first = shown == null;

        usageLens.clear();
        lineHighlighter.clearHighlight();
        textArea.setCodeFoldingEnabled(false);
        textArea.setBracketMatchingEnabled(false);
        loaded.document.addDocumentListener(sourceListener());
        textArea.setDocument(loaded.document);
        textArea.setEditable(true);
        shown = loaded.source;
        shownVersion = loaded.version;
        dirty = false;
        compilerParser.setEnabled(false);
        compileToolbar.hideToolbar();
        commentGutter.sourceShown();
        updateGutter();

        SwingUtilities.invokeLater(() ->
        {
            textArea.setBracketMatchingEnabled(true);
            textArea.setAnimateBracketMatching(true);
            textArea.setPaintMatchedBracketPair(true);
            textArea.setCodeFoldingEnabled(textArea.getDocument().getLength() < FOLDABLE_LENGTH);
        });

        Runnable navigation = pendingNavigation;
        pendingNavigation = null;
        if (navigation != null)
        {
            navigation.run();
        }
        else if (first)
        {
            textArea.setCaretPosition(0);
        }
        else
        {
            restoreCaretAndScroll(caretLine, caretColumn, viewPosition);
        }
        refresh();
    }

    private void updateGutter()
    {
        commentGutter.updateIcons();
        runGutter.updateIcons();
        breakpointGutter.updateIcons();
        runtimeHints.update();
        usageLens.scheduleUpdate();
    }

    /**
     * Sets whether annotations are hidden, which typed source follows once it is compiled or discarded.
     *
     * @param omit whether to hide annotations
     */
    public void setOmitAnnotations(boolean omit)
    {
        if (omitAnnotations != omit)
        {
            omitAnnotations = omit;
            showIfOnScreen();
        }
    }

    /** Copies the selection to the clipboard, if any. */
    public void copySelection()
    {
        String selected = getSelectedText();
        if (selected != null && !selected.isEmpty())
        {
            StringSelection selection = new StringSelection(selected);
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, null);
        }
    }

    /**
     * Moves the caret to a line and focuses the editor, loading the source first if needed; an out-of-range line is ignored.
     *
     * @param line the 1-based line
     */
    public void goToLine(int line)
    {
        whenShown(() ->
        {
            if (line > 0 && line <= textArea.getLineCount())
            {
                restoreCaret(line - 1, 0);
                textArea.requestFocus();
            }
        });
    }

    /** Shows the inline search panel. */
    public void showFindDialog()
    {
        searchPanel.showPanel();
    }

    /**
     * Returns the editor's selection.
     *
     * @return the selected text, or null when nothing is selected
     */
    public String getSelectedText()
    {
        String selected = textArea.getSelectedText();
        return selected == null || shown == null ? selected : shown.getLiterals().expand(selected);
    }

    /**
     * Finds and selects the next case-insensitive match of the text, loading the source first if needed.
     *
     * @param text the text to find; null or empty does nothing
     */
    public void scrollToText(String text)
    {
        if (text != null && !text.isEmpty())
        {
            whenShown(() -> SearchEngine.find(textArea, new SearchContext(text)));
        }
    }

    /**
     * Sets the code font size.
     *
     * @param size the point size
     */
    public void setFontSize(int size)
    {
        textArea.setFont(JStudioTheme.getCodeFont(size));
    }

    /**
     * Turns word wrap on or off.
     *
     * @param enabled whether to wrap
     */
    public void setWordWrap(boolean enabled)
    {
        textArea.setLineWrap(enabled);
    }

    /** What a compile made of the typed source. */
    @AllArgsConstructor
    private static final class Compiled
    {
        private final CompilationResult result;
        private final MemberLines lines;
        private final int version;
    }

    /** The source of the class, in a document that is ready to be shown. */
    @AllArgsConstructor
    private static final class Loaded
    {
        private final ShownSource source;
        private final int version;
        private final RSyntaxDocument document;
    }
}
