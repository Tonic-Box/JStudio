package com.tonic.ui.editor.cfg;

import com.tonic.ui.graph.diagram.GraphLabel;
import com.tonic.ui.graph.diagram.GraphVertexRenderer;
import com.tonic.ui.graph.diagram.VertexStyle;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.SyntaxColors;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewArrayInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewInstruction;
import com.tonic.yabr.analysis.ssa.ir.PhiInstruction;
import com.tonic.yabr.analysis.ssa.ir.TypeCheckInstruction;

import java.awt.Color;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shows the blocks of a control flow graph with the start of their code. */
final class CFGBlockVertexRenderer implements GraphVertexRenderer<CFGBlockVertex>
{

    private static final int MAX_LINES = 15;
    private static final int MAX_LINE_LENGTH = 50;
    private static final Pattern VALUE = Pattern.compile("\\bv\\d+\\b");

    @Override
    public GraphLabel label(CFGBlockVertex vertex)
    {
        GraphLabel.Builder label = new GraphLabel.Builder();
        CFGBlock block = vertex.getBlock();
        if (block.isExceptionHandler())
        {
            label.title("catch (" + block.getHandlerType() + ")", VertexStyle.HANDLER.getColor()).newLine();
        }
        if (block.getStartOffset() == 0)
        {
            label.title("entry:", VertexStyle.ENTRY.getColor()).newLine();
        }

        if (!vertex.isShowIR())
        {
            addBytecode(label, block.getInstructions());
        }
        else if (vertex.getIrBlock() == null)
        {
            label.words("No IR available", GraphLabel.FADED);
        }
        else
        {
            addIR(label, vertex.getIrBlock());
        }
        return label.build();
    }

    private static void addBytecode(GraphLabel.Builder label, List<Instruction> instructions)
    {
        for (Instruction instruction : instructions.subList(0, Math.min(MAX_LINES, instructions.size())))
        {
            label.words(String.format("%04d: ", instruction.getOffset()), GraphLabel.FADED);
            label.words(GraphLabel.cut(instruction.toString(), MAX_LINE_LENGTH), JStudioTheme.getTextPrimary()).newLine();
        }
        label.more(instructions.size() - MAX_LINES);
    }

    private static void addIR(GraphLabel.Builder label, IRBlock block)
    {
        List<IRInstruction> instructions = block.getAllInstructions();
        for (IRInstruction instruction : instructions.subList(0, Math.min(MAX_LINES, instructions.size())))
        {
            String text = GraphLabel.cut(instruction.toString(), MAX_LINE_LENGTH);
            Color color = colorOf(instruction);
            Matcher values = VALUE.matcher(text);
            int end = 0;
            while (values.find())
            {
                label.words(text.substring(end, values.start()), color).words(values.group(), SyntaxColors.getIrValue());
                end = values.end();
            }
            label.words(text.substring(end), color).newLine();
        }
        label.more(instructions.size() - MAX_LINES);
    }

    private static Color colorOf(IRInstruction instruction)
    {
        if (instruction instanceof PhiInstruction)
        {
            return SyntaxColors.getIrPhi();
        }
        if (instruction.isTerminator())
        {
            return SyntaxColors.getIrControl();
        }
        if (instruction instanceof InvokeInstruction)
        {
            return SyntaxColors.getIrInvoke();
        }
        if (instruction instanceof FieldAccessInstruction)
        {
            return SyntaxColors.getIrGetField();
        }
        if (instruction instanceof NewInstruction || instruction instanceof NewArrayInstruction)
        {
            return SyntaxColors.getIrNew();
        }
        return instruction instanceof TypeCheckInstruction ? SyntaxColors.getIrCast() : JStudioTheme.getTextPrimary();
    }

    @Override
    public VertexStyle style(CFGBlockVertex vertex)
    {
        if (vertex.getBlock().getStartOffset() == 0)
        {
            return VertexStyle.ENTRY;
        }
        return vertex.getBlock().isExceptionHandler() ? VertexStyle.HANDLER : VertexStyle.BLOCK;
    }
}
