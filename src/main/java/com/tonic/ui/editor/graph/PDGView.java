package com.tonic.ui.editor.graph;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.editor.graph.render.PDGVertexRenderer;
import com.tonic.ui.graph.diagram.Diagram;
import com.tonic.ui.graph.diagram.EdgeStyle;
import com.tonic.util.Failures;
import com.tonic.yabr.analysis.graph.export.PDGDOTExporter;
import com.tonic.yabr.analysis.pdg.PDG;
import com.tonic.yabr.analysis.pdg.PDGBuilder;
import com.tonic.yabr.analysis.pdg.edge.PDGEdge;
import com.tonic.yabr.analysis.ssa.SSA;

import java.util.List;
import java.util.stream.Collectors;

/** The program dependence graph view: the graph of one method, or those of all methods side by side. */
public class PDGView extends AbstractGraphView
{

    /**
     * Creates the view.
     *
     * @param classEntry the class to graph
     */
    public PDGView(ClassEntryModel classEntry)
    {
        super(classEntry, true);
    }

    @Override
    protected Drawing prepare(MethodEntryModel chosen)
    {
        if (chosen != null)
        {
            return diagram -> draw(chosen, diagram);
        }

        List<MethodEntryModel> methods = classEntry.getMethods().stream().filter(method -> method.getMethodEntry().getCodeAttribute() != null).collect(Collectors.toList());
        return diagram ->
        {
            StringBuilder text = new StringBuilder();
            for (MethodEntryModel method : methods)
            {
                diagram.stopIfCancelled();
                text.append("// Method: ").append(method.getName()).append("\n");
                try
                {
                    text.append(draw(method, diagram));
                }
                catch (RuntimeException e)
                {
                    text.append("// Failed: ").append(Failures.describe(e));
                }
                text.append("\n\n");
            }
            return text.toString();
        };
    }

    private String draw(MethodEntryModel method, Diagram diagram)
    {
        PDG graph = PDGBuilder.build(new SSA(classEntry.getClassFile().getConstPool()).lift(method.getMethodEntry()));
        diagram.addVertices(graph.getNodes(), new PDGVertexRenderer());
        for (PDGEdge edge : graph.getEdges())
        {
            String variable = edge.getVariable();
            EdgeStyle style = edge.getType().isControlDependence() ? EdgeStyle.CONTROL : EdgeStyle.DATA;
            diagram.addEdge(edge.getSource(), edge.getTarget(), variable == null ? "" : variable, style.getStyle());
        }
        return new PDGDOTExporter().export(graph);
    }
}
