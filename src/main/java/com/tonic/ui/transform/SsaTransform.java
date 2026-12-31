package com.tonic.ui.transform;

import com.tonic.yabr.analysis.ssa.SSA;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.function.Consumer;

/** A change to the intermediate form of a method that keeps what the method does. */
@Getter
@RequiredArgsConstructor
public enum SsaTransform
{
    CONSTANT_FOLDING("Constant Folding", "Evaluate constant expressions at compile time", true, SSA::withConstantFolding),
    COPY_PROPAGATION("Copy Propagation", "Replace copies with their source values", true, SSA::withCopyPropagation),
    DEAD_CODE_ELIMINATION("Dead Code Elimination", "Remove unreachable and unused code", true, SSA::withDeadCodeElimination),
    ALGEBRAIC_SIMPLIFICATION("Algebraic Simplification", "Apply mathematical identities (x+0=x)", false, SSA::withAlgebraicSimplification),
    STRENGTH_REDUCTION("Strength Reduction", "Replace expensive ops with cheaper ones", false, SSA::withStrengthReduction),
    REASSOCIATION("Reassociation", "Reorder ops to enable folding", false, SSA::withReassociate),
    PHI_CONSTANT_PROPAGATION("Phi Constant Propagation", "Simplify phi nodes with identical inputs", false, SSA::withPhiConstantPropagation),
    PEEPHOLE_OPTIMIZATIONS("Peephole Optimizations", "Pattern-based local optimizations", false, SSA::withPeepholeOptimizations),
    COMMON_SUBEXPRESSION_ELIMINATION("Common Subexpression Elimination", "Reuse identical expressions", false, SSA::withCommonSubexpressionElimination),
    NULL_CHECK_ELIMINATION("Null Check Elimination", "Remove redundant null checks", false, SSA::withNullCheckElimination),
    CONDITIONAL_CONSTANT_PROPAGATION("Conditional Constant Propagation", "Propagate constants through branches", false, SSA::withConditionalConstantPropagation),
    LOOP_INVARIANT_CODE_MOTION("Loop Invariant Code Motion", "Move loop-invariant code out", false, SSA::withLoopInvariantCodeMotion),
    LOOP_PREDICATION("Loop Predication", "Convert loop guards to predicates", false, SSA::withLoopPredication),
    JUMP_THREADING("Jump Threading", "Eliminate redundant jump chains", false, SSA::withJumpThreading),
    BLOCK_MERGING("Block Merging", "Merge adjacent blocks", false, SSA::withBlockMerging),
    CONTROL_FLOW_REDUCIBILITY("Control Flow Reducibility", "Convert irreducible to reducible CFG", false, SSA::withControlFlowReducibility),
    DUPLICATE_BLOCK_MERGING("Duplicate Block Merging", "Merge duplicated blocks", false, SSA::withDuplicateBlockMerging),
    REDUNDANT_COPY_ELIMINATION("Redundant Copy Elimination", "Remove identity copies", false, SSA::withRedundantCopyElimination),
    BIT_TRACKING_DCE("Bit-Tracking DCE", "Eliminate unused bit operations", false, SSA::withBitTrackingDCE),
    CORRELATED_VALUE_PROPAGATION("Correlated Value Propagation", "Use branch info for optimization", false, SSA::withCorrelatedValuePropagation);

    private final String title;
    private final String description;
    private final boolean standard;
    private final Consumer<SSA> addition;

    /**
     * Makes a pipeline run the transform, after those it runs already.
     *
     * @param pipeline the pipeline
     */
    public void addTo(SSA pipeline)
    {
        addition.accept(pipeline);
    }
}
