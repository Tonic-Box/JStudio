package com.tonic.plugin.analyses;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.CallNode;
import com.tonic.plugin.api.AnalysisApi.CallSite;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.callgraph.CallGraphNode;
import com.tonic.yabr.analysis.common.MethodReference;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The call graph of a project. */
final class CallGraphApiImpl implements AnalysisApi.CallGraphApi
{

    private static final int UNKNOWN_LINE = -1;

    private final ProjectModel project;

    CallGraphApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public void build()
    {
        project.callGraph();
    }

    @Override
    public List<CallSite> getCallersOf(String className, String methodName)
    {
        CallGraph graph = project.callGraph();
        String owner = internalName(className);
        return around(owner, methodName, graph::getCallers).stream().map(caller -> new CallSite(caller.getOwner(), caller.getName(), owner, methodName, UNKNOWN_LINE)).collect(Collectors.toList());
    }

    @Override
    public List<CallSite> getCalleesOf(String className, String methodName)
    {
        CallGraph graph = project.callGraph();
        String owner = internalName(className);
        return around(owner, methodName, graph::getCallees).stream().map(callee -> new CallSite(owner, methodName, callee.getOwner(), callee.getName(), UNKNOWN_LINE)).collect(Collectors.toList());
    }

    private Set<MethodReference> around(String owner, String methodName, Function<MethodReference, Set<MethodReference>> edges)
    {
        return findMethods(owner, methodName).stream().map(edges).flatMap(Collection::stream).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public List<String> getCallChain(String fromClass, String fromMethod, String toClass, String toMethod)
    {
        CallGraph graph = project.callGraph();
        Set<MethodReference> targets = Set.copyOf(findMethods(internalName(toClass), toMethod));
        Map<MethodReference, MethodReference> reachedFrom = new HashMap<>();
        Deque<MethodReference> pending = new ArrayDeque<>();
        for (MethodReference start : findMethods(internalName(fromClass), fromMethod))
        {
            reachedFrom.put(start, null);
            pending.add(start);
        }
        while (!pending.isEmpty())
        {
            MethodReference method = pending.poll();
            if (targets.contains(method))
            {
                LinkedList<String> chain = new LinkedList<>();
                for (MethodReference step = method; step != null; step = reachedFrom.get(step))
                {
                    chain.addFirst(nameOf(step));
                }
                return chain;
            }
            for (MethodReference callee : graph.getCallees(method))
            {
                if (!reachedFrom.containsKey(callee))
                {
                    reachedFrom.put(callee, method);
                    pending.add(callee);
                }
            }
        }
        return List.of();
    }

    @Override
    public Set<String> getReachableMethods(String className, String methodName)
    {
        Set<MethodReference> reachable = project.callGraph().getReachableFrom(findMethods(internalName(className), methodName));
        return reachable.stream().map(CallGraphApiImpl::nameOf).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    @Override
    public boolean canReach(String fromClass, String fromMethod, String toClass, String toMethod)
    {
        return !getCallChain(fromClass, fromMethod, toClass, toMethod).isEmpty();
    }

    @Override
    public int getCallCount(String className, String methodName)
    {
        return getCallersOf(className, methodName).size();
    }

    @Override
    public List<CallNode> getCallersToDepth(String className, String methodName, String descriptor, int depth, int maxNodes)
    {
        return walk(new MethodReference(internalName(className), methodName, descriptor), project.callGraph()::getCallers, depth, maxNodes);
    }

    @Override
    public List<CallNode> getCalleesToDepth(String className, String methodName, String descriptor, int depth, int maxNodes)
    {
        return walk(new MethodReference(internalName(className), methodName, descriptor), project.callGraph()::getCallees, depth, maxNodes);
    }

    private static List<CallNode> walk(MethodReference focus, Function<MethodReference, Set<MethodReference>> edges, int maxDepth, int maxNodes)
    {
        List<CallNode> found = new ArrayList<>();
        Set<MethodReference> seen = new LinkedHashSet<>();
        Set<MethodReference> frontier = Set.of(focus);
        for (int depth = 1; depth <= maxDepth && !frontier.isEmpty(); depth++)
        {
            Set<MethodReference> next = new LinkedHashSet<>();
            for (MethodReference method : frontier)
            {
                for (MethodReference edge : edges.apply(method))
                {
                    if (found.size() == maxNodes)
                    {
                        return found;
                    }
                    if (seen.add(edge))
                    {
                        found.add(new CallNode(edge.getOwner(), edge.getName(), edge.getDescriptor(), depth));
                        next.add(edge);
                    }
                }
            }
            frontier = next;
        }
        return found;
    }

    private List<MethodReference> findMethods(String owner, String methodName)
    {
        return project.callGraph().getPoolNodes().stream().map(CallGraphNode::getReference).filter(method -> method.getOwner().equals(owner) && method.getName().equals(methodName)).collect(Collectors.toList());
    }

    private static String internalName(String className)
    {
        return className.replace('.', '/');
    }

    private static String nameOf(MethodReference method)
    {
        return method.getOwner() + "." + method.getName();
    }
}
