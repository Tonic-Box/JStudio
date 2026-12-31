package com.tonic.ui.editor.graph;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassPools;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.editor.graph.render.SDGVertexRenderer;
import com.tonic.ui.graph.diagram.Diagram;
import com.tonic.ui.graph.diagram.EdgeStyle;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.analysis.graph.export.SDGDOTExporter;
import com.tonic.yabr.analysis.pdg.edge.PDGDependenceType;
import com.tonic.yabr.analysis.pdg.edge.PDGEdge;
import com.tonic.yabr.analysis.pdg.sdg.SDG;
import com.tonic.yabr.analysis.pdg.sdg.SDGBuilder;
import com.tonic.yabr.analysis.ssa.ProgramModel;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.ClassPool;

import java.io.IOException;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** The system dependence graph view: the calls and parameters that join the methods of a class, all of them or one with its callers and callees. */
public class SDGView extends AbstractGraphView
{

    /**
     * Creates the view.
     *
     * @param classEntry the class to graph
     */
    public SDGView(ClassEntryModel classEntry)
    {
        super(classEntry, true);
    }

    @Override
    protected Drawing prepare(MethodEntryModel chosen)
    {
        MethodReference method = chosen == null ? null : new MethodReference(classEntry.getClassName(), chosen.getName(), chosen.getMethodEntry().getDesc());
        return diagram -> draw(method, diagram);
    }

    private String draw(MethodReference chosen, Diagram diagram) throws IOException
    {
        ClassPool pool = ClassPools.withCopyOf(classEntry.getClassFile());
        CallGraph calls = CallGraph.build(pool);
        Map<MethodReference, IRMethod> bodies = ProgramModel.of(pool).bodies();
        if (chosen != null)
        {
            Set<MethodReference> shown = new HashSet<>(calls.getCallers(chosen));
            shown.addAll(calls.getCallees(chosen));
            shown.add(chosen);
            bodies.keySet().retainAll(shown);
        }
        diagram.stopIfCancelled();

        SDG graph = SDGBuilder.build(calls, bodies);
        diagram.addVertices(graph.getAllNodes(), new SDGVertexRenderer());
        for (PDGEdge edge : graph.getParameterEdges())
        {
            EdgeStyle style = edge.getType() == PDGDependenceType.CALL ? EdgeStyle.FLOW : EdgeStyle.DATA;
            diagram.addEdge(edge.getSource(), edge.getTarget(), "", style.getStyle());
        }
        for (PDGEdge edge : graph.getSummaryEdges())
        {
            diagram.addEdge(edge.getSource(), edge.getTarget(), "summary", EdgeStyle.CONTROL.getStyle());
        }
        return new SDGDOTExporter().export(graph);
    }
}
