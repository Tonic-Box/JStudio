package com.tonic.ui.editor.graph.render;

import com.tonic.ui.graph.diagram.GraphLabel;
import com.tonic.ui.graph.diagram.GraphVertexRenderer;
import com.tonic.ui.graph.diagram.VertexStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.pdg.node.PDGNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGActualInNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGActualOutNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGCallNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGEntryNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGFormalInNode;
import com.tonic.yabr.analysis.pdg.sdg.node.SDGFormalOutNode;

/** Shows the nodes of system dependence graphs. */
public class SDGVertexRenderer implements GraphVertexRenderer<PDGNode>
{

    private static final int MAX_NAME_LENGTH = 35;

    @Override
    public GraphLabel label(PDGNode node)
    {
        GraphLabel.Builder label = new GraphLabel.Builder();
        VertexStyle style = style(node);
        if (node instanceof SDGEntryNode)
        {
            String name = ((SDGEntryNode) node).getMethodName();
            label.title("entry:", style.getColor()).newLine();
            label.words("method: ", GraphLabel.FADED).words(name(name == null ? null : name.substring(name.lastIndexOf('.') + 1)), JStudioTheme.getTextSecondary());
        }
        else if (node instanceof SDGCallNode)
        {
            label.title("call:", style.getColor()).newLine();
            label.words("target: ", GraphLabel.FADED).words(name(((SDGCallNode) node).getTargetName()), JStudioTheme.getTextSecondary());
        }
        else if (node instanceof SDGFormalInNode)
        {
            label.title("formal_in:", style.getColor()).newLine().words("param[" + ((SDGFormalInNode) node).getParameterIndex() + "]", GraphLabel.FADED);
        }
        else if (node instanceof SDGFormalOutNode)
        {
            label.title("formal_out:", style.getColor()).newLine().words("return value", GraphLabel.FADED);
        }
        else if (node instanceof SDGActualInNode)
        {
            label.title("actual_in:", style.getColor()).newLine().words("arg[" + ((SDGActualInNode) node).getParameterIndex() + "]", GraphLabel.FADED);
        }
        else if (node instanceof SDGActualOutNode)
        {
            label.title("actual_out:", style.getColor()).newLine().words("result", GraphLabel.FADED);
        }
        else
        {
            label.title(node.getType().name().toLowerCase() + ":", JStudioTheme.getTextPrimary());
        }
        return label.build();
    }

    private static String name(String name)
    {
        return GraphLabel.cut(name, MAX_NAME_LENGTH);
    }

    @Override
    public VertexStyle style(PDGNode node)
    {
        if (node instanceof SDGEntryNode)
        {
            return VertexStyle.ENTRY;
        }
        if (node instanceof SDGCallNode)
        {
            return VertexStyle.CALL;
        }
        if (node instanceof SDGFormalInNode || node instanceof SDGActualInNode)
        {
            return VertexStyle.BLOCK;
        }
        if (node instanceof SDGFormalOutNode || node instanceof SDGActualOutNode)
        {
            return VertexStyle.EXIT;
        }
        return VertexStyle.NODE;
    }
}
