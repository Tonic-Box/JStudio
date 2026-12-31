package com.tonic.ui.editor.callgraph;

import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.callgraph.CallGraphNode;
import com.tonic.yabr.analysis.callgraph.CallSite;
import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.analysis.ssa.ir.InvokeType;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** The methods that call one method or are called by it, directly or through others, and the calls among them. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class CallNeighbourhood
{

    private final CallGraph graph;
    private final MethodReference focus;
    private final Set<MethodReference> methods;
    private final List<Call> calls;

    /**
     * Collects the methods around a method.
     *
     * @param graph the call graph
     * @param focus the method
     * @param depth the most calls between the method and another one
     * @param followed tells which methods are followed further, which leaves out the insides of libraries
     * @return the methods, with the given one first, and the calls among them
     */
    public static CallNeighbourhood of(CallGraph graph, MethodReference focus, int depth, Predicate<MethodReference> followed)
    {
        Set<MethodReference> methods = new LinkedHashSet<>();
        methods.add(focus);
        methods.addAll(reached(focus, depth, followed, graph::getCallers));
        methods.addAll(reached(focus, depth, followed, graph::getCallees));

        List<Call> calls = new ArrayList<>();
        for (MethodReference caller : methods)
        {
            for (MethodReference callee : graph.getCallees(caller))
            {
                if (methods.contains(callee))
                {
                    calls.add(new Call(caller, callee, invokeType(graph.getNode(caller), callee)));
                }
            }
        }
        return new CallNeighbourhood(graph, focus, methods, calls);
    }

    private static Set<MethodReference> reached(MethodReference focus, int depth, Predicate<MethodReference> followed, Function<MethodReference, Collection<MethodReference>> next)
    {
        Set<MethodReference> reached = new LinkedHashSet<>();
        List<MethodReference> ring = List.of(focus);
        for (int i = 0; i < depth && !ring.isEmpty(); i++)
        {
            List<MethodReference> outer = new ArrayList<>();
            for (MethodReference method : ring)
            {
                for (MethodReference neighbour : next.apply(method))
                {
                    if (reached.add(neighbour) && followed.test(neighbour))
                    {
                        outer.add(neighbour);
                    }
                }
            }
            ring = outer;
        }
        return reached;
    }

    private static InvokeType invokeType(CallGraphNode caller, MethodReference callee)
    {
        if (caller != null)
        {
            for (CallSite site : caller.getOutgoingCalls())
            {
                if (site.getTarget().equals(callee))
                {
                    return site.getInvokeType();
                }
            }
        }
        return null;
    }

    /**
     * Tells whether a method is outside the classes of the call graph.
     *
     * @param method the method
     * @return true if it is
     */
    public boolean isExternal(MethodReference method)
    {
        return graph.getNode(method) == null;
    }

    /** One method calling another. */
    @Getter
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Call
    {

        private final MethodReference caller;
        private final MethodReference callee;
        private final InvokeType invokeType;

        /**
         * Returns the color that tells how the method is called.
         *
         * @return a number sign and six hexadecimal digits
         */
        public String getColor()
        {
            if (invokeType == null)
            {
                return "#888888";
            }
            switch (invokeType)
            {
                case VIRTUAL:
                    return "#00dd00";
                case STATIC:
                    return "#00dddd";
                case SPECIAL:
                    return "#dddd00";
                case INTERFACE:
                    return "#dd00dd";
                default:
                    return "#dd8800";
            }
        }
    }
}
