package com.tonic.plugin.analyses;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.DataFlowResult;
import com.tonic.plugin.api.AnalysisApi.TaintFlow;
import com.tonic.yabr.analysis.dataflow.DataFlowEdge;
import com.tonic.yabr.analysis.dataflow.DataFlowGraph;
import com.tonic.yabr.analysis.dataflow.DataFlowNode;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** The flow of values within the methods of a project. */
final class DataFlowApiImpl implements AnalysisApi.DataFlowApi
{

    private final ProjectModel project;

    DataFlowApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public Optional<DataFlowResult> analyze(String className, String methodName, String descriptor)
    {
        return DataFlowGraphs.of(project, className, methodName, descriptor).map(graph ->
        {
            List<AnalysisApi.DataFlowNode> nodes = graph.getNodes().stream().map(DataFlowApiImpl::node).collect(Collectors.toList());
            List<AnalysisApi.DataFlowEdge> edges = graph.getEdges().stream().map(edge -> new AnalysisApi.DataFlowEdge(edge.getSource().getId(), edge.getTarget().getId(), edge.getType().name())).collect(Collectors.toList());
            return new DataFlowResult(className, methodName, nodes, edges);
        });
    }

    @Override
    public List<TaintFlow> trackTaint(String className, String methodName, String descriptor)
    {
        List<TaintFlow> flows = new ArrayList<>();
        DataFlowGraphs.of(project, className, methodName, descriptor).ifPresent(graph -> graph.getPotentialSources().forEach(source -> flows.addAll(flowsFrom(source, graph))));
        return flows;
    }

    private static List<TaintFlow> flowsFrom(DataFlowNode source, DataFlowGraph graph)
    {
        Map<DataFlowNode, DataFlowNode> reachedFrom = new LinkedHashMap<>();
        Deque<DataFlowNode> pending = new ArrayDeque<>();
        reachedFrom.put(source, null);
        pending.add(source);
        while (!pending.isEmpty())
        {
            DataFlowNode reached = pending.poll();
            graph.getOutgoingEdges(reached).stream().map(DataFlowEdge::getTarget).filter(target -> !reachedFrom.containsKey(target)).forEach(target ->
            {
                reachedFrom.putIfAbsent(target, reached);
                pending.add(target);
            });
        }
        List<TaintFlow> flows = new ArrayList<>();
        for (DataFlowNode sink : reachedFrom.keySet())
        {
            if (sink != source && sink.getType().canBeTaintSink())
            {
                LinkedList<AnalysisApi.DataFlowNode> path = new LinkedList<>();
                for (DataFlowNode step = sink; step != null; step = reachedFrom.get(step))
                {
                    path.addFirst(node(step));
                }
                flows.add(new TaintFlow(path));
            }
        }
        return flows;
    }

    private static AnalysisApi.DataFlowNode node(DataFlowNode node)
    {
        int line = node.getInstruction() == null ? -1 : node.getInstruction().getLine();
        return new AnalysisApi.DataFlowNode(node.getId(), node.getType().name(), node.getDescription(), line);
    }
}
