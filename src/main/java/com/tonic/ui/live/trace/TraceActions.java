package com.tonic.ui.live.trace;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Symbol;
import com.tonic.service.TypeRelations;
import com.tonic.service.live.LiveAttachService;
import com.tonic.service.live.LiveProject;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;
import com.tonic.util.Settings;
import com.tonic.yabr.type.AccessFlags;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Starts and stops to trace methods of the attached JVM. */
public final class TraceActions
{

    private static final int MOST_REASONS = 10;

    private final MainFrame mainFrame;
    private final Runnable changed;

    /**
     * Creates the actions of a main window.
     *
     * @param mainFrame the window that shows the results
     * @param changed is run on the event thread after other methods are traced than before
     */
    public TraceActions(MainFrame mainFrame, Runnable changed)
    {
        this.mainFrame = mainFrame;
        this.changed = changed;
    }

    /**
     * Tells whether calls are reported.
     *
     * @param symbol a method, or a class for any of its methods
     * @return true if it is traced
     */
    public boolean isTraced(Symbol symbol)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        return live != null && !tracedOf(live, symbol).isEmpty();
    }

    private static List<MemberName> tracedOf(LiveProject live, Symbol symbol)
    {
        if (symbol.isMethod())
        {
            MemberName inJvm = live.getNames().toJvm().memberAfter(symbol.getMember());
            return live.getTracer().getMethods().contains(inJvm) ? List.of(inJvm) : List.of();
        }
        String inJvm = live.getNames().toJvm().classAfter(symbol.getClassName());
        return live.getTracer().getMethods().stream().filter(method -> method.getOwner().equals(inJvm)).collect(Collectors.toList());
    }

    /**
     * Traces a method or stops to. An abstract method stands for those that implement it, and a class for all its methods.
     *
     * @param symbol the method or class
     */
    public void toggle(Symbol symbol)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live == null)
        {
            mainFrame.showWarning("Attach to a live JVM first (Attach -> Attach to Live JVM).");
            return;
        }
        if (symbol.getMember() != null && !symbol.isMethod())
        {
            mainFrame.showInfo("Only methods and classes can be traced, and " + symbol.getMember().getName() + " is a field.");
            return;
        }
        List<MemberName> traced = tracedOf(live, symbol);
        if (traced.isEmpty())
        {
            trace(live, symbol);
        }
        else
        {
            stop(traced);
        }
    }

    private void trace(LiveProject live, Symbol symbol)
    {
        String name = DescriptorParser.extractSimpleName(symbol.getClassName()) + (symbol.isMethod() ? "." + symbol.getMember().getName() : "");
        int most = Settings.getInstance().getTracedCallsPerSecond();
        BackgroundTask.start("Tracing " + name, progress ->
        {
            List<MemberName> methods = methodsOf(live.getProject(), symbol).map(live.getNames().toJvm()::memberAfter).collect(Collectors.toList());
            return methods.isEmpty() ? null : live.getTracer().trace(methods, most);
        }, refused ->
        {
            changed.run();
            if (refused == null)
            {
                mainFrame.showInfo("The project has no code for " + name + " that could be traced.");
            }
            else if (!refused.isEmpty())
            {
                mainFrame.showWarning(describe(live, refused));
            }
        }, failure -> fail("Tracing " + name + " failed: ").accept(failure));
    }

    private static Stream<MemberName> methodsOf(ProjectModel project, Symbol symbol)
    {
        ClassEntryModel owner = project.getClass(symbol.getClassName());
        if (owner == null)
        {
            return Stream.empty();
        }
        if (!symbol.isMethod())
        {
            return owner.getMethods().stream().filter(TraceActions::isWorthTracing).map(method -> nameOf(owner, method));
        }
        MethodEntryModel method = owner.getMethod(symbol.getMember().getName(), symbol.getMember().getDescriptor());
        if (method == null || !method.isAbstract())
        {
            return Stream.of(symbol.getMember());
        }
        return new TypeRelations(project).getOverriding(symbol.getMember()).stream().filter(each -> project.getClass(each.getOwner()).getMethod(each.getName(), each.getDescriptor()).hasCode());
    }

    /** Leaves out what never runs again and what only calls the method it stands for. */
    private static boolean isWorthTracing(MethodEntryModel method)
    {
        return method.hasCode() && !method.isStaticInitializer() && !AccessFlags.isBridge(method.getAccessFlags());
    }

    private static MemberName nameOf(ClassEntryModel owner, MethodEntryModel method)
    {
        return new MemberName(owner.getClassName(), method.getName(), method.getDescriptor());
    }

    private static String describe(LiveProject live, Map<MemberName, String> refused)
    {
        String reasons = refused.entrySet().stream().limit(MOST_REASONS).map(each -> live.getNames().toProject().memberAfter(each.getKey()) + ": " + each.getValue()).collect(Collectors.joining("\n"));
        int more = refused.size() - MOST_REASONS;
        return "These methods are not traced:\n" + reasons + (more > 0 ? "\nand " + more + " more" : "");
    }

    private Consumer<Throwable> fail(String what)
    {
        return failure ->
        {
            changed.run();
            mainFrame.showWarning(what + Failures.describe(failure));
        };
    }

    /** Gives every traced method its own code back. */
    public void stopAll()
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null)
        {
            stop(live.getTracer().getMethods());
        }
    }

    void stop(Collection<MemberName> methodsInJvm)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null && !methodsInJvm.isEmpty())
        {
            BackgroundTask.start("Ending the trace", progress ->
            {
                live.getTracer().stop(methodsInJvm);
                return null;
            }, done -> changed.run(), fail("Some methods are still traced: "));
        }
    }

    void setMostInSecond(int most)
    {
        Settings.getInstance().setTracedCallsPerSecond(most);
        LiveProject live = LiveAttachService.getInstance().getLive();
        if (live != null)
        {
            SwingWorkers.run(() ->
            {
                live.getTracer().setMostInSecond(most);
                return null;
            }, done ->
            {
            }, fail("The number of calls could not be changed: "));
        }
    }
}
