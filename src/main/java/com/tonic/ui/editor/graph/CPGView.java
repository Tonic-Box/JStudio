package com.tonic.ui.editor.graph;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassPools;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.editor.graph.render.CPGVertexRenderer;
import com.tonic.ui.graph.diagram.Diagram;
import com.tonic.ui.graph.diagram.EdgeStyle;
import com.tonic.yabr.analysis.cpg.CPGBuilder;
import com.tonic.yabr.analysis.cpg.CodePropertyGraph;
import com.tonic.yabr.analysis.cpg.edge.CPGEdge;
import com.tonic.yabr.analysis.cpg.edge.CPGEdgeType;
import com.tonic.yabr.analysis.graph.export.CPGDOTExporter;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.IOException;
import java.util.ArrayList;

/** The code property graph view: the graph of all methods of a class, or of one of them alone. */
public class CPGView extends AbstractGraphView
{

    /**
     * Creates the view.
     *
     * @param classEntry the class to graph
     */
    public CPGView(ClassEntryModel classEntry)
    {
        super(classEntry, true);
    }

    @Override
    protected Drawing prepare(MethodEntryModel chosen)
    {
        MethodEntry method = chosen == null ? null : chosen.getMethodEntry();
        return diagram -> draw(method, diagram);
    }

    private String draw(MethodEntry chosen, Diagram diagram) throws IOException
    {
        ClassPool pool = ClassPools.withCopyOf(classEntry.getClassFile());
        if (chosen != null)
        {
            keepOnly(pool.get(classEntry.getClassName()), chosen);
        }

        CodePropertyGraph graph = CPGBuilder.forClassPool(pool).withCallGraph().withPDG().build();
        diagram.stopIfCancelled();
        diagram.addVertices(graph.getAllNodes(), new CPGVertexRenderer());
        for (CPGEdge edge : graph.getAllEdges())
        {
            diagram.addEdge(edge.getSource(), edge.getTarget(), labelOf(edge.getType()), styleOf(edge.getType()).getStyle());
        }
        return new CPGDOTExporter().export(graph);
    }

    private static void keepOnly(ClassFile classFile, MethodEntry kept)
    {
        for (MethodEntry method : new ArrayList<>(classFile.getMethods()))
        {
            if (!method.getName().equals(kept.getName()) || !method.getDesc().equals(kept.getDesc()))
            {
                classFile.removeMethod(method.getName(), method.getDesc());
            }
        }
    }

    private static String labelOf(CPGEdgeType type)
    {
        switch (type)
        {
            case CFG_TRUE:
                return "T";
            case CFG_FALSE:
                return "F";
            case CFG_EXCEPTION:
                return "exc";
            default:
                return "";
        }
    }

    private static EdgeStyle styleOf(CPGEdgeType type)
    {
        if (type.isCFGEdge())
        {
            return EdgeStyle.FLOW;
        }
        return type.isControlDependenceEdge() ? EdgeStyle.CONTROL : EdgeStyle.DATA;
    }
}
