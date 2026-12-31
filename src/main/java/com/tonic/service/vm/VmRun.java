package com.tonic.service.vm;

import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Outcome;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** How one method run in a VM ended, and what it took. */
@Getter
@AllArgsConstructor(access = AccessLevel.PACKAGE)
public final class VmRun
{

    private final Outcome outcome;
    private final long instructionsExecuted;
    private final long milliseconds;
    private final String failure;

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

    /**
     * Returns the class of what the method threw.
     *
     * @return the internal name, with slashes, or null when it threw nothing
     */
    public String getThrownClass()
    {
        ObjectInstance exception = outcome.getException();
        return exception == null ? null : exception.getClassName();
    }
}
