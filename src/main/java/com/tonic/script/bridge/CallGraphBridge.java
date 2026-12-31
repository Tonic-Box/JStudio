package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.NamePatterns;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.callgraph.CallGraphNode;
import com.tonic.yabr.analysis.common.MethodReference;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Tells scripts which methods call which. */
public final class CallGraphBridge extends AbstractBridge
{

    private static final String MAIN_DESCRIPTOR = "([Ljava/lang/String;)V";

    private final ProjectModel project;
    private final ProjectReferences references;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public CallGraphBridge(ProjectModel project)
    {
        super("callgraph");
        this.project = project;
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("build", () -> graph() != null);
        object.function("methodCount", () -> graph().size());
        object.function("edgeCount", () -> graph().edgeCount());
        object.function("getAllMethods", () -> wrapAll(projectMethods()));
        object.function("findMethods", this::findMethods);
        object.function("getCallers", method -> wrapAll(neighbours(method, graph()::getCallers)));
        object.function("getCallees", method -> wrapAll(neighbours(method, graph()::getCallees)));
        object.function("getTransitiveCallers", method -> wrapAll(reach(find(method), graph()::getCallers)));
        object.function("getTransitiveCallees", method -> wrapAll(reach(find(method), graph()::getCallees)));
        object.function("getReachableFrom", this::getReachableFrom);
        object.function("canReach", (from, to) -> canReach(find(from), find(to)));
        object.function("findEntryPoints", () -> wrapAll(graph().getPoolNodes().stream().filter(CallGraphBridge::isEntryPoint).map(CallGraphNode::getReference)));
        object.function("findDeadMethods", () -> wrapAll(graph().findMethodsWithNoCallers().stream()));
    }

    private CallGraph graph()
    {
        return project.callGraph();
    }

    private List<MethodReference> find(ScriptValue method)
    {
        return references.references(method, graph());
    }

    private Stream<MethodReference> projectMethods()
    {
        return graph().getPoolNodes().stream().map(CallGraphNode::getReference);
    }

    private Stream<MethodReference> neighbours(ScriptValue method, Function<MethodReference, Set<MethodReference>> next)
    {
        return find(method).stream().flatMap(each -> next.apply(each).stream()).distinct();
    }

    private static Stream<MethodReference> reach(List<MethodReference> start, Function<MethodReference, Set<MethodReference>> next)
    {
        Set<MethodReference> reached = new LinkedHashSet<>(start);
        Deque<MethodReference> open = new ArrayDeque<>(start);
        while (!open.isEmpty())
        {
            next.apply(open.remove()).stream().filter(reached::add).forEach(open::add);
        }
        return reached.stream().filter(method -> !start.contains(method));
    }

    private List<ScriptObject> getReachableFrom(ScriptValue methods)
    {
        List<ScriptValue> starts = methods.isArray() ? methods.asArray() : List.of(methods);
        return wrapAll(graph().getReachableFrom(starts.stream().flatMap(start -> find(start).stream()).collect(Collectors.toList())).stream());
    }

    private boolean canReach(Collection<MethodReference> from, Collection<MethodReference> to)
    {
        return from.stream().anyMatch(start -> to.stream().anyMatch(end -> graph().canReach(start, end)));
    }

    private static boolean isEntryPoint(CallGraphNode node)
    {
        MethodReference method = node.getReference();
        return "main".equals(method.getName()) && MAIN_DESCRIPTOR.equals(method.getDescriptor()) || method.isStaticInitializer() || method.isConstructor() && !node.hasCaller();
    }

    private List<ScriptObject> findMethods(ScriptValue filter)
    {
        if (filter.isFunction())
        {
            ScriptFunction test = filter.asFunction();
            return wrapAll(projectMethods()).stream().filter(method -> test.callWith(method).asBoolean()).collect(Collectors.toList());
        }
        Predicate<String> name = matcher(filter.asObject().get("name"), NamePatterns::forMembers);
        Predicate<String> owner = matcher(filter.asObject().get("owner"), NamePatterns::forClasses);
        return wrapAll(projectMethods().filter(method -> name.test(method.getName()) && owner.test(method.getOwner())));
    }

    private static Predicate<String> matcher(ScriptValue wanted, Function<String, Pattern> read)
    {
        if (wanted.isNull())
        {
            return name -> true;
        }
        Pattern pattern = read.apply(wanted.asString());
        return name -> pattern.matcher(name).matches();
    }

    private static List<ScriptObject> wrapAll(Stream<MethodReference> methods)
    {
        return methods.map(CallGraphBridge::wrap).collect(Collectors.toList());
    }

    private static ScriptObject wrap(MethodReference method)
    {
        String signature = method.getName() + method.getDescriptor();
        ScriptObject object = new ScriptObject(method).value("owner", method.getOwner()).value("className", method.getOwner()).value("name", method.getName());
        return object.value("desc", method.getDescriptor()).value("fullName", method.getOwner() + "." + signature).value("signature", signature);
    }
}
