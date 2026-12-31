package com.tonic.simulation.model;

import com.tonic.yabr.analysis.ssa.ir.BranchInstruction;
import lombok.Getter;

/** A medium-severity finding for a branch whose condition always evaluated the same way during simulation. */
@Getter
public class OpaquePredicate extends SimulationFinding
{

    /** The name of the branch's comparison, or GOTO when it has none. */
    private final String conditionType;
    private final boolean alwaysTrue;

    /**
     * Creates an opaque-predicate finding.
     *
     * @param className the owning class's internal name
     * @param methodName the method's name
     * @param methodDesc the method's descriptor
     * @param branchInstruction the branch
     * @param alwaysTrue whether the condition was always true rather than always false
     */
    public OpaquePredicate(String className, String methodName, String methodDesc, BranchInstruction branchInstruction, boolean alwaysTrue)
    {
        super(className, methodName, methodDesc, FindingType.OPAQUE_PREDICATE, Severity.MEDIUM, offsetOf(branchInstruction), blockIdOf(branchInstruction));
        this.conditionType = branchInstruction.getCondition() == null ? "GOTO" : branchInstruction.getCondition().name();
        this.alwaysTrue = alwaysTrue;
    }

    @Override
    public String getTitle()
    {
        return "Opaque Predicate (always " + (alwaysTrue ? "true" : "false") + ")";
    }

    @Override
    public String getDescription()
    {

        return "Branch condition at block " + blockId +
                " always evaluates to " + (alwaysTrue ? "true" : "false") +
                ".\n\n" +
                "Condition: " + conditionType +
                "\n\nThis may indicate:" +
                "\n• Intentional obfuscation to confuse analysis" +
                "\n• Anti-tampering or anti-debugging check" +
                "\n• Dead code from optimization failure" +
                "\n• Unused conditional compilation artifact";
    }

    @Override
    public String getRecommendation()
    {
        if (alwaysTrue)
        {
            return "The branch can be replaced with an unconditional jump to the true target. " +
                    "The false branch is dead code and can be removed.";
        }
        else
        {
            return "The branch can be replaced with an unconditional jump to the false target. " +
                    "The true branch is dead code and can be removed.";
        }
    }

    @Override
    public String toString()
    {
        return "OpaquePredicate[block=" + blockId +
                ", always=" + (alwaysTrue ? "true" : "false") +
                ", offset=" + bytecodeOffset + "]";
    }
}
