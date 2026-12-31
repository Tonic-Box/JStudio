package com.tonic.ui.editor.cfg;

import com.tonic.event.EventBus;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.editor.graph.AbstractGraphView;
import com.tonic.ui.graph.diagram.Diagram;
import com.tonic.ui.graph.diagram.EdgeStyle;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;

import javax.swing.ButtonGroup;
import javax.swing.JToggleButton;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The control flow graph view of one chosen method, drawn with bytecode or IR in each block. */
public class ControlFlowView extends AbstractGraphView
{

    private boolean showIR = false;

    /**
     * Creates the view.
     *
     * @param classEntry the class whose methods can be chosen
     */
    public ControlFlowView(ClassEntryModel classEntry)
    {
        super(classEntry, false);
        JToggleButton bytecodeButton = option(new JToggleButton("Bytecode", true), () -> setShowIR(false));
        JToggleButton irButton = option(new JToggleButton("IR"), () -> setShowIR(true));
        ButtonGroup modes = new ButtonGroup();
        modes.add(bytecodeButton);
        modes.add(irButton);
        addOptions(bytecodeButton, irButton);
        canvas.onOpen(vertex -> EventBus.getInstance().post(new CFGBlockSelectedEvent((CFGBlockVertex) vertex)));
    }

    private void setShowIR(boolean shown)
    {
        showIR = shown;
        reload();
    }

    @Override
    protected Drawing prepare(MethodEntryModel method)
    {
        boolean withIR = showIR;
        return diagram -> draw(method, withIR, diagram);
    }

    private String draw(MethodEntryModel method, boolean withIR, Diagram diagram)
    {
        List<CFGBlock> blocks = new CFGBuilder().buildCFG(method.getMethodEntry());
        IRMethod body = withIR ? new SSA(classEntry.getClassFile().getConstPool()).lift(method.getMethodEntry()) : null;
        Map<CFGBlock, CFGBlockVertex> vertices = blocks.stream().collect(Collectors.toMap(Function.identity(), block -> new CFGBlockVertex(block, withIR, body == null ? null : irOf(block, body))));

        diagram.addVertices(blocks.stream().map(vertices::get).collect(Collectors.toList()), new CFGBlockVertexRenderer());
        for (CFGBlock block : blocks)
        {
            for (CFGEdge edge : block.getOutEdges())
            {
                diagram.addEdge(vertices.get(block), vertices.get(edge.getTarget()), "", EdgeStyle.of(edge.getType().getColor()));
            }
        }
        return new CFGDOTExporter().export(blocks, method.getName() + method.getMethodEntry().getDesc());
    }

    private static IRBlock irOf(CFGBlock block, IRMethod body)
    {
        IRBlock inside = null;
        for (IRBlock candidate : body.getBlocks())
        {
            int offset = candidate.getBytecodeOffset();
            if (offset == block.getStartOffset())
            {
                return candidate;
            }
            if (inside == null && offset > block.getStartOffset() && offset < block.getEndOffset())
            {
                inside = candidate;
            }
        }
        return inside;
    }
}
