package com.tonic.ui.vm;

import com.tonic.yabr.analysis.execution.vm.Outcome;
import lombok.Getter;

/** How one method run in a VM ended, and how many instructions it took. */
@Getter
public final class VmRun
{

    private final Outcome outcome;
    private final long instructionsExecuted;
    @Getter
    private final String failure;

    VmRun(Outcome outcome, long instructionsExecuted, String failure)
    {
        this.outcome = outcome;
        this.instructionsExecuted = instructionsExecuted;
        this.failure = failure;
    }

    /**
     * Tells whether the method returned.
     *
     * @return false when it threw or did not finish
     */
    public boolean isSuccess()
    {
        return failure == null;
    }

    /**
     * Returns what the method returned.
     *
     * @return a boxed primitive, a VM object, or null for a null reference, for void and for a failed run
     */
    public Object getReturnValue()
    {
        return outcome.getValue();
    }

}
