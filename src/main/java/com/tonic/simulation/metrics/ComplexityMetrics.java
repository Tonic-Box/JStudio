package com.tonic.simulation.metrics;

import com.tonic.yabr.analysis.ssa.analysis.DominatorTree;
import com.tonic.yabr.analysis.ssa.analysis.LoopAnalysis;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.BranchInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.SwitchInstruction;
import lombok.Getter;

/** How complex one method is, measured on its lifted form. */
@Getter
public final class ComplexityMetrics
{

    private final int cyclomaticComplexity;
    private final int blockCount;
    private final int branchCount;
    private final int loopCount;
    private final int instructionCount;

    /**
     * Measures a method.
     *
     * @param method the lifted method
     */
    public ComplexityMetrics(IRMethod method)
    {
        int instructions = 0;
        int branches = 0;
        int switchCases = 0;
        for (IRBlock block : method.getBlocks())
        {
            instructions += block.getInstructions().size();
            IRInstruction last = block.getTerminator();
            branches += last instanceof BranchInstruction ? 1 : 0;
            switchCases += last instanceof SwitchInstruction ? ((SwitchInstruction) last).getCases().size() : 0;
        }
        this.blockCount = method.getBlocks().size();
        this.instructionCount = instructions;
        this.branchCount = branches;
        this.cyclomaticComplexity = 1 + branches + switchCases;
        this.loopCount = countLoops(method);
    }

    private static int countLoops(IRMethod method)
    {
        DominatorTree dominators = new DominatorTree(method);
        dominators.compute();
        LoopAnalysis loops = new LoopAnalysis(method, dominators);
        loops.compute();
        return loops.getLoops().size();
    }

    /**
     * Rates the cyclomatic complexity.
     *
     * @return Simple up to 5, Moderate up to 10, Complex up to 20, otherwise Very Complex
     */
    public String getComplexityRating()
    {
        if (cyclomaticComplexity <= 5)
        {
            return "Simple";
        }
        if (cyclomaticComplexity <= 10)
        {
            return "Moderate";
        }
        return cyclomaticComplexity <= 20 ? "Complex" : "Very Complex";
    }
}
