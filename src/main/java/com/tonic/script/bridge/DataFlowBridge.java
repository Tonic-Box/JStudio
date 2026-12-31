package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.dataflow.DataFlowEdge;
import com.tonic.yabr.analysis.dataflow.DataFlowGraph;
import com.tonic.yabr.analysis.dataflow.DataFlowNode;
import com.tonic.yabr.analysis.dataflow.DataFlowNodeType;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Tells scripts how values flow through one method. */
public final class DataFlowBridge extends AbstractBridge
{

    private final ProjectReferences references;
    private DataFlowGraph graph;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public DataFlowBridge(ProjectModel project)
    {
        super("dataflow");
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("build", this::build);
        object.function("nodeCount", () -> graph().getNodeCount());
        object.function("edgeCount", () -> graph().getEdgeCount());
        object.function("getNodes", () -> wrapAll(graph().getNodes()));
        object.function("getEdges", () -> graph().getEdges().stream().map(DataFlowBridge::wrap).collect(Collectors.toList()));
        object.function("getSources", () -> wrapAll(graph().getPotentialSources()));
        object.function("getSinks", () -> wrapAll(graph().getPotentialSinks()));
        object.function("getParams", () -> wrapAll(graph().getNodesByType(DataFlowNodeType.PARAM)));
        object.function("getInvokes", () -> wrapAll(graph().getNodesByType(DataFlowNodeType.INVOKE_RESULT)));
        object.function("getNodesByType", type -> wrapAll(graph().getNodesByType(typeOf(type.asString()))));
        object.function("getReachable", node -> wrapAll(graph().getReachableNodes(node(node))));
        object.function("getFlowingInto", node -> wrapAll(graph().getFlowingIntoNodes(node(node))));
        object.function("flowsTo", (source, sink) -> graph().getReachableNodes(node(source)).contains(node(sink)));
        object.function("taintAnalysis", this::findFlows);
    }

    private boolean build(ScriptValue method)
    {
        graph = new DataFlowGraph(references.lift(method));
        graph.build();
        return true;
    }

    private DataFlowGraph graph()
    {
        if (graph == null)
        {
            throw new ScriptException("Call dataflow.build with a method first");
        }
        return graph;
    }

    private static DataFlowNodeType typeOf(String name)
    {
        try
        {
            return DataFlowNodeType.valueOf(name.toUpperCase());
        }
        catch (IllegalArgumentException e)
        {
            throw new ScriptException("There is no type of node called '" + name + "'");
        }
    }

    private DataFlowNode node(ScriptValue value)
    {
        int id = value.isObject() ? value.asObject().get("id").asInt() : value.asInt();
        return graph().getNodes().stream().filter(node -> node.getId() == id).findFirst().orElseThrow(() -> new ScriptException("There is no node " + id));
    }

    private List<ScriptObject> findFlows(ScriptValue sources, ScriptValue sinks)
    {
        Collection<DataFlowNode> starts = sources.isArray() ? nodes(sources) : isNamed(sources, "params") ? graph().getNodesByType(DataFlowNodeType.PARAM) : graph().getPotentialSources();
        Collection<DataFlowNode> ends = sinks.isArray() ? nodes(sinks) : isNamed(sinks, "invokes") ? graph().getNodesByType(DataFlowNodeType.INVOKE_ARG) : graph().getPotentialSinks();
        return starts.stream().flatMap(start ->
        {
            Set<DataFlowNode> reached = graph().getReachableNodes(start);
            return ends.stream().filter(reached::contains).map(end -> new ScriptObject().value("source", wrap(start)).value("sink", wrap(end)));
        }).collect(Collectors.toList());
    }

    private List<DataFlowNode> nodes(ScriptValue values)
    {
        return values.asArray().stream().map(this::node).collect(Collectors.toList());
    }

    private static boolean isNamed(ScriptValue value, String name)
    {
        return value.isString() && value.asString().equalsIgnoreCase(name);
    }

    private static List<ScriptObject> wrapAll(Collection<DataFlowNode> nodes)
    {
        return nodes.stream().map(DataFlowBridge::wrap).collect(Collectors.toList());
    }

    private static ScriptObject wrap(DataFlowNode node)
    {
        ScriptObject object = new ScriptObject(node).value("id", node.getId()).value("type", node.getType().name()).value("name", node.getName()).value("description", node.getDescription());
        return object.value("blockId", node.getBlockId()).value("instrIndex", node.getInstructionIndex()).value("isSource", node.getType().canBeTaintSource()).value("isSink", node.getType().canBeTaintSink());
    }

    private static ScriptObject wrap(DataFlowEdge edge)
    {
        return new ScriptObject(edge).value("sourceId", edge.getSource().getId()).value("targetId", edge.getTarget().getId()).value("type", edge.getType().name()).value("source", wrap(edge.getSource())).value("target", wrap(edge.getTarget()));
    }
}
