package com.tonic.ui.editor.graph.render;

import com.tonic.ui.graph.diagram.GraphLabel;
import com.tonic.ui.graph.diagram.GraphVertexRenderer;
import com.tonic.ui.graph.diagram.VertexStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.yabr.analysis.pdg.node.PDGInstructionNode;
import com.tonic.yabr.analysis.pdg.node.PDGNode;
import com.tonic.yabr.analysis.pdg.node.PDGRegionNode;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.PhiInstruction;

import java.awt.Color;

/** Shows the nodes of program dependence graphs. */
public class PDGVertexRenderer implements GraphVertexRenderer<PDGNode>
{

    private static final int MAX_LINES = 10;
    private static final int MAX_LINE_LENGTH = 50;
    private static final int MAX_LABEL_LENGTH = 45;

    @Override
    public GraphLabel label(PDGNode node)
    {
        GraphLabel.Builder label = new GraphLabel.Builder();
        VertexStyle style = style(node);
        Color color = style == VertexStyle.NODE ? JStudioTheme.getTextPrimary() : style.getColor();
        if (node instanceof PDGRegionNode)
        {
            PDGRegionNode region = (PDGRegionNode) node;
            String kind = region.isEntry() ? "entry:" : region.isExit() ? "exit:" : "region:";
            label.title(kind, style == VertexStyle.NODE ? JStudioTheme.getInfo() : color).newLine();
            if (region.getLabel() != null && !region.getLabel().isEmpty())
            {
                label.words(GraphLabel.cut(region.getLabel(), MAX_LABEL_LENGTH), GraphLabel.FADED);
            }
        }
        else if (node instanceof PDGInstructionNode)
        {
            IRInstruction instruction = ((PDGInstructionNode) node).getInstruction();
            label.title(style == VertexStyle.CALL ? "call:" : style == VertexStyle.PHI ? "phi:" : "instr:", color).newLine();
            label.lines(String.valueOf(instruction), MAX_LINES, MAX_LINE_LENGTH, JStudioTheme.getTextSecondary());
        }
        else
        {
            label.title(node.getType().name().toLowerCase() + ":", color);
        }
        return label.build();
    }

    @Override
    public VertexStyle style(PDGNode node)
    {
        switch (node.getType())
        {
            case ENTRY:
                return VertexStyle.ENTRY;
            case EXIT:
                return VertexStyle.EXIT;
            case PHI:
                return VertexStyle.PHI;
            case CALL_SITE:
                return VertexStyle.CALL;
            default:
                return node instanceof PDGInstructionNode ? styleOf(((PDGInstructionNode) node).getInstruction()) : VertexStyle.NODE;
        }
    }

    private static VertexStyle styleOf(IRInstruction instruction)
    {
        if (instruction instanceof InvokeInstruction)
        {
            return VertexStyle.CALL;
        }
        return instruction instanceof PhiInstruction ? VertexStyle.PHI : VertexStyle.NODE;
    }
}
