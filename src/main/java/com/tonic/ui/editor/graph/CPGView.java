package com.tonic.ui.editor.graph;

import com.tonic.model.ClassPools;
import com.tonic.yabr.analysis.cpg.CPGBuilder;
import com.tonic.yabr.analysis.cpg.CodePropertyGraph;
import com.tonic.yabr.analysis.cpg.edge.CPGEdge;
import com.tonic.yabr.analysis.cpg.node.CPGNode;
import com.tonic.yabr.analysis.graph.export.CPGDOTExporter;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.ui.editor.graph.render.CPGVertexRenderer;
import com.tonic.ui.editor.graph.render.GraphVertex;
import com.tonic.model.ClassEntryModel;

import java.util.HashMap;
import java.util.Map;

/** The code property graph view of a class. */
public class CPGView extends BaseGraphView
{

    private CodePropertyGraph cpg;
    private String prepareError = null;
    private final CPGVertexRenderer renderer = new CPGVertexRenderer();

    /**
     * Creates the view.
     *
     * @param classEntry the class to graph
     */
    public CPGView(ClassEntryModel classEntry)
    {
        super(classEntry);
        hideMethodFilter();
    }

    @Override
    protected void prepareGraphData()
    {
        cpg = null;
        prepareError = null;

        ClassFile classFile = classEntry.getClassFile();

        try
        {
            ClassPool pool = ClassPools.withCopyOf(classFile);
            cpg = CPGBuilder.forClassPool(pool)
                    .withCallGraph()
                    .withPDG()
                    .build();
        }
        catch (Exception e)
        {
            prepareError = "Failed to build CPG: " + e.getMessage();
        }
    }

    @Override
    protected void rebuildGraph()
    {
        clearGraph();

        if (prepareError != null)
        {
            showError(prepareError);
            return;
        }

        if (cpg == null)
        {
            return;
        }

        graph.getModel().beginUpdate();
        try
        {
            renderCPG();
            applyHierarchicalLayout();
        }
        finally
        {
            graph.getModel().endUpdate();
        }
    }

    private void renderCPG()
    {
        if (cpg == null) return;

        Object parent = graph.getDefaultParent();
        Map<CPGNode, Object> nodeMap = new HashMap<>();

        for (CPGNode node : cpg.getAllNodes())
        {
            GraphVertex<CPGNode> vertex = new GraphVertex<>(node, renderer);
            String style = vertex.getStyle();

            Object cell = graph.insertVertex(parent, null, vertex, 0, 0, 150, 60, style);
            graph.updateCellSize(cell);
            nodeMap.put(node, cell);
        }

        for (CPGEdge edge : cpg.getAllEdges())
        {
            Object source = nodeMap.get(edge.getSource());
            Object target = nodeMap.get(edge.getTarget());

            if (source != null && target != null)
            {
                String edgeLabel = getEdgeLabel(edge);
                String edgeStyle = getEdgeStyle(edge);
                graph.insertEdge(parent, null, edgeLabel, source, target, edgeStyle);
            }
        }
    }

    private String getEdgeLabel(CPGEdge edge)
    {
        switch (edge.getType())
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

    private String getEdgeStyle(CPGEdge edge)
    {
        if (edge.getType().isCFGEdge())
        {
            return "CFG";
        }
        if (edge.getType().isDataFlowEdge())
        {
            return "DATA";
        }
        if (edge.getType().isControlDependenceEdge())
        {
            return "CONTROL";
        }
        return "DATA";
    }

    @Override
    protected String generateDOT()
    {
        if (cpg == null)
        {
            return "// No CPG data available\n// Build the graph first by switching to this view";
        }

        try
        {
            CPGDOTExporter exporter = new CPGDOTExporter();
            return exporter.export(cpg);
        }
        catch (Exception e)
        {
            return "// Error generating DOT: " + e.getMessage();
        }
    }
}
