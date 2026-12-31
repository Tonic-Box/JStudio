package com.tonic.plugin.analyses;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.yabr.analysis.dataflow.DataFlowGraph;
import com.tonic.yabr.analysis.ssa.SSA;

import java.util.Optional;

/** Builds the data-flow graphs of methods. */
public final class DataFlowGraphs
{

    private DataFlowGraphs()
    {
    }

    /**
     * Builds the graph of one method as it is now.
     *
     * @param project the project
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return the graph, or empty when there is no such method or it has no code
     */
    public static Optional<DataFlowGraph> of(ProjectModel project, String className, String methodName, String descriptor)
    {
        ClassEntryModel owner = project.findClassByName(className);
        MethodEntryModel method = owner == null ? null : owner.getMethod(methodName, descriptor);
        if (method == null || method.getMethodEntry().getCodeAttribute() == null)
        {
            return Optional.empty();
        }
        DataFlowGraph graph = new DataFlowGraph(new SSA(owner.getClassFile().getConstPool()).lift(method.getMethodEntry()));
        graph.build();
        return Optional.of(graph);
    }
}
