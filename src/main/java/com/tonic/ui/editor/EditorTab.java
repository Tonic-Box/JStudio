package com.tonic.ui.editor;

import java.util.function.Consumer;
import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.ui.editor.ast.ASTView;
import com.tonic.ui.editor.attributes.AttributesView;
import com.tonic.ui.editor.bytecode.BytecodeView;
import com.tonic.ui.editor.callgraph.CallGraphView;
import com.tonic.ui.editor.statistics.StatisticsView;
import com.tonic.ui.editor.cfg.ControlFlowView;
import com.tonic.ui.editor.constpool.ConstPoolView;
import com.tonic.ui.editor.dual.DualView;
import com.tonic.ui.editor.graph.CPGView;
import com.tonic.ui.editor.graph.PDGView;
import com.tonic.ui.editor.graph.SDGView;
import com.tonic.ui.editor.hex.HexView;
import com.tonic.ui.editor.ir.IRView;
import com.tonic.ui.editor.llvm.LLVMView;
import com.tonic.ui.editor.source.SourceCodeView;
import com.tonic.ui.editor.view.EditorView;
import com.tonic.ui.live.heap.LiveInstancesView;
import com.tonic.ui.live.statics.LiveStaticsView;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.Comment;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.VisibleText;
import lombok.Getter;

import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/** The editor tab for one class, switchable between view modes. A view is built when it is first shown and gets its content in the background. */
public class EditorTab extends JPanel
{

    /**
     * -- GETTER --
     *  Get the class entry for this tab.
     */
    @Getter
    private final ClassEntryModel classEntry;
    private final SourceActions actions;
    private final CardLayout cardLayout;
    private final JPanel cardPanel;
    private final BreadcrumbBar breadcrumbBar;

    private final SourceCodeView sourceView;
    private final Map<ViewMode, EditorView> views = new EnumMap<>(ViewMode.class);

    private int fontSize = 12;
    private boolean wordWrap = false;
    private boolean annotationsOmitted = false;
    private boolean usageLensEnabled = false;

    private ViewMode currentMode = ViewMode.SOURCE;
    private Runnable viewModeListener = () ->
    {
    };
    private ProjectModel projectModel;

    /**
     * Creates the tab in source mode.
     *
     * @param classEntry the class to show
     * @param actions what its source has the main window do
     */
    public EditorTab(ClassEntryModel classEntry, SourceActions actions)
    {
        this.classEntry = classEntry;
        this.actions = actions;

        setLayout(new BorderLayout());
        setBackground(JStudioTheme.getBgTertiary());

        breadcrumbBar = new BreadcrumbBar();
        breadcrumbBar.show(classEntry.getClassName());
        add(breadcrumbBar, BorderLayout.NORTH);

        cardLayout = new CardLayout();
        cardPanel = new JPanel(cardLayout);
        cardPanel.setBackground(JStudioTheme.getBgTertiary());

        sourceView = new SourceCodeView(classEntry, actions);
        views.put(ViewMode.SOURCE, sourceView);
        cardPanel.add(sourceView, ViewMode.SOURCE.name());

        add(cardPanel, BorderLayout.CENTER);
    }

    private EditorView view(ViewMode mode)
    {
        EditorView view = views.get(mode);
        if (view == null)
        {
            view = createView(mode);
            view.setFontSize(fontSize);
            view.setWordWrap(wordWrap);
            views.put(mode, view);
            cardPanel.add((JPanel) view, mode.name());
        }
        return view;
    }

    private EditorView createView(ViewMode mode)
    {
        switch (mode)
        {
            case BYTECODE:
                return new BytecodeView(classEntry);
            case CONSTPOOL:
                return new ConstPoolView(classEntry);
            case HEX:
                return new HexView(load -> classEntry.getClassFile().write());
            case IR:
                return new IRView(classEntry);
            case LLVM:
                return new LLVMView(classEntry);
            case AST:
                return new ASTView(classEntry);
            case PDG:
                return new PDGView(classEntry);
            case SDG:
                return new SDGView(classEntry);
            case CPG:
                return new CPGView(classEntry);
            case CFG:
                return new ControlFlowView(classEntry);
            case CALLGRAPH:
                return new CallGraphView(classEntry, projectModel);
            case ATTRIBUTES:
                return new AttributesView(classEntry);
            case STATISTICS:
                return new StatisticsView(classEntry);
            case DUAL:
                return createDualView();
            case LIVE_INSTANCES:
                return new LiveInstancesView(classEntry);
            case LIVE_STATICS:
                return new LiveStaticsView(classEntry);
            default:
                throw new IllegalArgumentException(String.valueOf(mode));
        }
    }

    private DualView createDualView()
    {
        DualView dualView = new DualView(classEntry, actions);
        dualView.setProjectModel(projectModel);
        dualView.setOmitAnnotations(annotationsOmitted);
        dualView.setUsageLensEnabled(usageLensEnabled);
        return dualView;
    }

    private <T> Optional<T> existing(ViewMode mode, Class<T> type)
    {
        return Optional.ofNullable(views.get(mode)).map(type::cast);
    }

    /** @return the view mode the tab is showing */
    public ViewMode getViewMode()
    {
        return currentMode;
    }

    /**
     * Switches to a view mode, building the view on first use; each view loads its content in the background behind its own loading overlay.
     *
     * @param mode the mode to show
     */
    public void setViewMode(ViewMode mode)
    {
        boolean changed = currentMode != mode;
        this.currentMode = mode;
        EditorView view = view(mode);
        cardLayout.show(cardPanel, mode.name());
        view.refresh();

        if (changed)
        {
            viewModeListener.run();
        }
    }

    /**
     * Sets what runs after the tab changed to another view mode.
     *
     * @param listener the action
     */
    public void setViewModeListener(Runnable listener)
    {
        this.viewModeListener = listener;
    }

    /**
     * Sets whether the source omits annotations.
     *
     * @param omit true to hide annotations
     */
    public void setOmitAnnotations(boolean omit)
    {
        annotationsOmitted = omit;
        sourceView.setOmitAnnotations(omit);
        existing(ViewMode.DUAL, DualView.class).ifPresent(view -> view.setOmitAnnotations(omit));
    }

    /**
     * Turns usage-count lenses on or off in the source view and the dual view's source pane.
     *
     * @param enabled true to show the lenses
     */
    public void setUsageLensEnabled(boolean enabled)
    {
        usageLensEnabled = enabled;
        sourceView.setUsageLensEnabled(enabled);
        existing(ViewMode.DUAL, DualView.class).ifPresent(view -> view.setUsageLensEnabled(enabled));
    }

    /** Decompiles the class again and drops what its views show, for use after the class was changed from outside the tab. */
    public void reload()
    {
        breadcrumbBar.show(classEntry.getClassName());
        views.values().forEach(EditorView::reload);
    }

    /** Shows the class as it is after it, or one it refers to, was changed. */
    public void showChange()
    {
        breadcrumbBar.show(classEntry.getClassName());
        views.values().forEach(EditorView::showChange);
    }

    /**
     * Reports whether the tab holds source that was typed and not compiled.
     *
     * @return true if it does
     */
    public boolean isDirty()
    {
        return sourceView.isDirty() || existing(ViewMode.DUAL, DualView.class).filter(DualView::isDirty).isPresent();
    }

    /**
     * Returns the tab title.
     *
     * @return the class's simple name, or empty when it has none
     */
    public String getTitle()
    {
        return VisibleText.of(classEntry.getSimpleName());
    }

    /**
     * Returns the tab tooltip.
     *
     * @return the class's internal name, or empty when it has none
     */
    public String getTooltip()
    {
        return VisibleText.of(classEntry.getClassName());
    }

    /** Copies the showing view's selection to the clipboard. */
    public void copySelection()
    {
        view(currentMode).copySelection();
    }

    /**
     * Moves the showing view to a line.
     *
     * @param line the line number
     */
    public void goToLine(int line)
    {
        view(currentMode).goToLine(line);
    }

    /**
     * Highlights a line in the showing view and scrolls to it.
     *
     * @param line the line number; the source view is passed one less than the other views
     */
    public void highlightLine(int line)
    {
        view(currentMode).highlightLine(currentMode == ViewMode.SOURCE ? line - 1 : line);
    }

    /**
     * Shows the line a comment is on in the source view.
     *
     * @param comment a comment on the tab's class
     */
    public void showComment(Comment comment)
    {
        setViewMode(ViewMode.SOURCE);
        sourceView.showComment(comment);
    }

    /** Opens the showing view's find bar. */
    public void showFindDialog()
    {
        view(currentMode).showFindDialog();
    }

    /**
     * Finds the method at the caret of the source view.
     *
     * @return the method, or null where the caret is outside a method or another view is showing
     */
    public MethodEntryModel getCurrentMethod()
    {
        return currentMode == ViewMode.SOURCE ? sourceView.methodAtCaret() : null;
    }

    /**
     * Finds what is at the caret of the source view.
     *
     * @param found receives the class, method or field that the name at the caret stands for, or else the one the caret is in, on the event thread
     */
    public void findSymbolAtCaret(Consumer<Symbol> found)
    {
        if (currentMode == ViewMode.SOURCE)
        {
            sourceView.findSymbolAtCaret(found);
        }
        else
        {
            found.accept(Symbol.of(classEntry.getClassName()));
        }
    }

    /**
     * Goes to a declaration in the source view.
     *
     * @param symbol the class, method or field
     * @return true if the source view is showing and has the declaration
     */
    public boolean showDeclaration(Symbol symbol)
    {
        return currentMode == ViewMode.SOURCE && sourceView.showDeclaration(symbol);
    }

    /**
     * Returns the showing view's selected text.
     *
     * @return the selection, or null when nothing is selected or the view is loading
     */
    public String getSelectedText()
    {
        return view(currentMode).getSelectedText();
    }

    /**
     * Scrolls the showing view to a method; views without method navigation search for its name.
     *
     * @param method the method
     */
    public void scrollToMethod(MethodEntryModel method)
    {
        showMethod(method.getMethodEntry().getName(), method.getMethodEntry().getDesc());
    }

    private void showMethod(String methodName, String methodDesc)
    {
        EditorView view = view(currentMode);
        if (view instanceof SourceCodeView)
        {
            ((SourceCodeView) view).scrollToMethodDeclaration(methodName, methodDesc);
        }
        else if (view instanceof BytecodeView)
        {
            ((BytecodeView) view).scrollToMethod(methodName, methodDesc);
        }
        else if (view instanceof DualView)
        {
            ((DualView) view).scrollToMethod(methodName, methodDesc);
        }
        else
        {
            view.scrollToText(methodName);
        }
    }

    /**
     * Scrolls to and highlights a field's declaration in the source or bytecode view; other views are left as they are.
     *
     * @param field the field
     */
    public void scrollToField(FieldEntryModel field)
    {
        EditorView view = view(currentMode);
        if (view instanceof SourceCodeView)
        {
            ((SourceCodeView) view).scrollToFieldDeclaration(new MemberName(field.getOwner().getClassName(), field.getName(), field.getDescriptor()));
        }
        else if (view instanceof BytecodeView)
        {
            ((BytecodeView) view).scrollToField(field.getName());
        }
    }

    /**
     * Sets the font size of every view, including those loaded later.
     *
     * @param size the font size in points
     */
    public void setFontSize(int size)
    {
        this.fontSize = size;
        for (EditorView view : views.values())
        {
            view.setFontSize(size);
        }
    }

    /**
     * Sets word wrap in every view, including those loaded later.
     *
     * @param enabled true to wrap lines
     */
    public void setWordWrap(boolean enabled)
    {
        this.wordWrap = enabled;
        for (EditorView view : views.values())
        {
            view.setWordWrap(enabled);
        }
    }

    /**
     * Sets the project the views navigate within.
     *
     * @param projectModel the open project
     */
    public void setProjectModel(ProjectModel projectModel)
    {
        this.projectModel = projectModel;
        sourceView.setProjectModel(projectModel);
        existing(ViewMode.DUAL, DualView.class).ifPresent(view -> view.setProjectModel(projectModel));
    }

    /**
     * Switches to the bytecode view and highlights the instruction at a bytecode offset.
     *
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param pc the bytecode offset
     * @return false when the class has no such method
     */
    public boolean navigateToPC(String methodName, String methodDesc, int pc)
    {
        setViewMode(ViewMode.BYTECODE);
        ((BytecodeView) view(ViewMode.BYTECODE)).highlightPC(methodName, methodDesc, pc);
        return hasMethod(methodName, methodDesc);
    }

    /**
     * Tells whether the tab can show the code of a class as it is.
     *
     * @param className the internal name of the class
     * @return true for the class of the tab, and in the source also for one declared inside it
     */
    public boolean shows(String className)
    {
        return classEntry.getClassName().equals(className) || currentMode == ViewMode.SOURCE && sourceView.shows(className);
    }

    /**
     * Shows an instruction without taking the keyboard: in the bytecode if that is showing, and otherwise as the source line it works for.
     *
     * @param place the instruction
     */
    public void showPlace(CodePlace place)
    {
        if (currentMode == ViewMode.BYTECODE)
        {
            ((BytecodeView) view(ViewMode.BYTECODE)).showPlace(place);
        }
        else if (currentMode == ViewMode.DUAL)
        {
            ((DualView) view(ViewMode.DUAL)).showPlace(place);
        }
        else
        {
            setViewMode(ViewMode.SOURCE);
            sourceView.showPlace(place);
        }
    }

    /**
     * Switches to the source view and scrolls to the statement at a bytecode offset, selecting a token on that line.
     *
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param pc the bytecode offset
     * @param selectToken the text to select on the line
     * @return false when the source has no line map, so the caller can fall back to method navigation
     */
    public boolean navigateToSourceOffset(String methodName, String methodDesc, int pc, String selectToken)
    {
        setViewMode(ViewMode.SOURCE);
        return sourceView.scrollToSourceOffset(methodName, methodDesc, pc, selectToken);
    }

    /**
     * Scrolls the showing view to a method; views without method navigation search for its name.
     *
     * @param methodName the method's name
     * @param methodDesc the method's descriptor, or null or empty to match by name
     * @return false when the class has no such method
     */
    public boolean navigateToMethod(String methodName, String methodDesc)
    {
        String desc = methodDesc == null || methodDesc.isEmpty() ? null : methodDesc;
        showMethod(methodName, desc);
        return hasMethod(methodName, desc);
    }

    private boolean hasMethod(String methodName, String methodDesc)
    {
        return classEntry.getMethods().stream().anyMatch(method -> method.getName().equals(methodName) && (methodDesc == null || method.getMethodEntry().getDesc().equals(methodDesc)));
    }
}
