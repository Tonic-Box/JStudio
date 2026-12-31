package com.tonic.service.vm;

import com.tonic.yabr.analysis.execution.vm.VmListener;
import com.tonic.yabr.parser.MethodEntry;

/** Watches one run of a method. What building the arguments does is not part of it. */
public interface RunListener extends VmListener
{

    /**
     * Called before the method runs.
     *
     * @param machine the VM it runs in
     * @param method the method
     */
    default void onStart(VmInstance machine, MethodEntry method)
    {
    }

    /**
     * Called once the method has returned, thrown or been stopped.
     *
     * @param run how it ended
     */
    default void onEnd(VmRun run)
    {
    }
}
