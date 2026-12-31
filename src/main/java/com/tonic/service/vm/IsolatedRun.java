package com.tonic.service.vm;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.yabr.parser.ClassPool;

/** One run of a method in a VM of its own, so that neither earlier runs nor other tools affect it. */
public final class IsolatedRun
{

    private final CallArguments call;
    private final boolean stubbed;
    private final ClassPool pool;
    private final VmLimits limits;
    private VmInstance machine;
    private boolean stopped;

    /**
     * Prepares a run on the current project with the saved limits.
     *
     * @param call the method and its arguments
     * @param stubbed true to answer the calls the method makes with default values, false to run them
     * @throws IllegalStateException if no project is loaded
     */
    public IsolatedRun(CallArguments call, boolean stubbed)
    {
        this.call = call;
        this.stubbed = stubbed;
        this.pool = VMExecutionService.getInstance().getClassPool();
        this.limits = VmLimits.saved();
    }

    /**
     * Runs the method and waits until it ends. A run is executed once.
     *
     * @param listener told what the method does, or null for none
     * @return the result
     */
    public ExecutionResult execute(RunListener listener)
    {
        return start().run(call, listener);
    }

    private synchronized VmInstance start()
    {
        machine = new VmInstance(pool, limits, !stubbed);
        if (stopped)
        {
            machine.stop();
        }
        return machine;
    }

    /**
     * Runs the method, waits until it ends and records the calls it makes.
     *
     * @return the result with the calls
     */
    public ExecutionResult trace()
    {
        CallTracer tracer = new CallTracer(VMExecutionService.getInstance()::isProjectClass);
        ExecutionResult result = execute(tracer);
        return result.toBuilder().methodCalls(tracer.getCalls()).traceCut(tracer.isCut()).build();
    }

    /** Stops the run at the next opportunity, also one that has not begun yet; may be called from any thread. */
    public synchronized void stop()
    {
        stopped = true;
        if (machine != null)
        {
            machine.stop();
        }
    }
}
