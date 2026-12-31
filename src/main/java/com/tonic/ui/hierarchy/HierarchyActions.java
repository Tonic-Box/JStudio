package com.tonic.ui.hierarchy;

import com.tonic.model.ProjectModel;
import com.tonic.model.Symbol;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.Load;
import com.tonic.util.Failures;

import java.util.List;
import java.util.function.Function;

/** Shows what a class or method builds on and what builds on it, and leads there. */
public final class HierarchyActions
{

    private final MainFrame mainFrame;

    /**
     * Creates the actions of a main window.
     *
     * @param mainFrame the window to show the results in
     */
    public HierarchyActions(MainFrame mainFrame)
    {
        this.mainFrame = mainFrame;
    }

    /**
     * Shows everything a class extends and implements, and everything that extends and implements it.
     *
     * @param className the internal name of the class
     */
    public void showTypes(String className)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        show("Hierarchy of " + HierarchyNodes.nameOf(Symbol.of(className)), work -> new HierarchyNodes(project).aroundType(className));
    }

    /**
     * Goes to what overrides or implements a method, or extends or implements a class. Where that is more than one, it shows them.
     *
     * @param symbol the class or method
     */
    public void goToImplementation(Symbol symbol)
    {
        String name = HierarchyNodes.nameOf(symbol);
        goTo("Implementations of " + name, nodes -> nodes.implementing(symbol), "Nothing in the project " + (symbol.isMethod() ? "overrides " : "extends or implements ") + name);
    }

    /**
     * Goes to what a method overrides or implements, or what a class extends or implements. Where that is more than one, it shows them.
     *
     * @param symbol the class or method
     */
    public void goToSuper(Symbol symbol)
    {
        String name = HierarchyNodes.nameOf(symbol);
        goTo("Super of " + name, nodes -> nodes.above(symbol), name + (symbol.isMethod() ? " overrides nothing" : " extends and implements nothing"));
    }

    private void goTo(String title, Function<HierarchyNodes, HierarchyNode> search, String nothing)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        SwingWorkers.run(() -> search.apply(new HierarchyNodes(project)), found ->
        {
            List<HierarchyNode> targets = found.getChildren();
            if (targets.isEmpty())
            {
                mainFrame.getStatusBar().setMessage(nothing);
            }
            else if (targets.size() == 1)
            {
                mainFrame.getNavigation().open(targets.get(0).getSymbol());
            }
            else
            {
                show(title, work -> found);
            }
        }, failure -> ConsoleLogService.getInstance().error("The hierarchy could not be read: " + Failures.describe(failure)));
    }

    private void show(String title, Load.Work<HierarchyNode> read)
    {
        mainFrame.getSidePanel().showResults(title, new HierarchyPanel(read, mainFrame.getNavigation()::open));
    }
}
