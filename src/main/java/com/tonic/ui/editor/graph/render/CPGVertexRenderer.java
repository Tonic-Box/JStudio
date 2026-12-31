package com.tonic.ui.editor.graph.render;

import com.tonic.ui.graph.diagram.GraphLabel;
import com.tonic.ui.graph.diagram.GraphVertexRenderer;
import com.tonic.ui.graph.diagram.VertexStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.cpg.node.BlockNode;
import com.tonic.yabr.analysis.cpg.node.CPGNode;
import com.tonic.yabr.analysis.cpg.node.CallSiteNode;
import com.tonic.yabr.analysis.cpg.node.InstructionNode;
import com.tonic.yabr.analysis.cpg.node.MethodNode;

/** Shows the nodes of code property graphs. */
public class CPGVertexRenderer implements GraphVertexRenderer<CPGNode>
{

    private static final int MAX_LINES = 10;
    private static final int MAX_LINE_LENGTH = 50;
    private static final int MAX_NAME_LENGTH = 40;
    private static final int MAX_LABEL_LENGTH = 45;

    @Override
    public GraphLabel label(CPGNode node)
    {
        GraphLabel.Builder label = new GraphLabel.Builder();
        VertexStyle style = style(node);
        if (node instanceof MethodNode)
        {
            label.title("method:", style.getColor()).newLine();
            label.words("name: ", GraphLabel.FADED).words(GraphLabel.cut(((MethodNode) node).getName(), MAX_NAME_LENGTH), JStudioTheme.getTextSecondary());
        }
        else if (node instanceof BlockNode)
        {
            BlockNode block = (BlockNode) node;
            label.title("block:", style.getColor()).words(block.isEntryBlock() ? " (entry)" : block.isExitBlock() ? " (exit)" : "", JStudioTheme.getTextPrimary()).newLine();
            label.words("id: ", GraphLabel.FADED).words("B" + block.getBlockId(), JStudioTheme.getTextSecondary());
        }
        else if (node instanceof InstructionNode)
        {
            label.title("instr:", JStudioTheme.getTextPrimary()).newLine();
            label.lines(String.valueOf(node.getLabel()), MAX_LINES, MAX_LINE_LENGTH, JStudioTheme.getTextSecondary());
        }
        else if (node instanceof CallSiteNode)
        {
            label.title("call:", style.getColor()).newLine();
            label.words("target: ", GraphLabel.FADED).words(GraphLabel.cut(((CallSiteNode) node).getTargetName(), MAX_NAME_LENGTH), JStudioTheme.getTextSecondary());
        }
        else
        {
            label.title(node.getNodeType().name().toLowerCase() + ":", JStudioTheme.getTextPrimary()).newLine();
            label.words(GraphLabel.cut(node.getLabel(), MAX_LABEL_LENGTH), GraphLabel.FADED);
        }
        return label.build();
    }

    @Override
    public VertexStyle style(CPGNode node)
    {
        switch (node.getNodeType())
        {
            case METHOD:
                return VertexStyle.ENTRY;
            case BLOCK:
                BlockNode block = (BlockNode) node;
                return block.isEntryBlock() ? VertexStyle.ENTRY : block.isExitBlock() ? VertexStyle.EXIT : VertexStyle.BLOCK;
            case CALL_SITE:
                return VertexStyle.CALL;
            default:
                return VertexStyle.NODE;
        }
    }
}
