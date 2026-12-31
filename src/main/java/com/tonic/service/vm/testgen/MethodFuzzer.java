package com.tonic.service.vm.testgen;

import com.tonic.service.vm.IsolatedRun;
import com.tonic.service.vm.VMExecutionService;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.arguments.FuzzOptions;
import com.tonic.service.vm.arguments.ObjectFactory;
import com.tonic.service.vm.arguments.ParamSpec;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.yabr.parser.MethodEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** Runs a method over generated inputs, each run in a VM of its own, so that a run can be repeated alone with the same outcome. */
public final class MethodFuzzer
{

    private final List<CallArguments> calls;
    private volatile boolean stopped;
    private volatile IsolatedRun current;

    /**
     * Prepares the runs.
     *
     * @param method the method
     * @param receiver how the object it is called on is made, null for a static method
     * @param parameters what is passed for each parameter
     * @param options what is tried where these are fuzzed
     * @throws IllegalArgumentException if it is not said how to make an object
     */
    public MethodFuzzer(MethodEntry method, ParamSpec receiver, List<ParamSpec> parameters, FuzzOptions options)
    {
        List<Object[]> values = ObjectFactory.generateArguments(parameters, options);
        if (receiver == null)
        {
            calls = values.stream().map(arguments -> new CallArguments(method, null, arguments)).collect(Collectors.toList());
            return;
        }
        List<Object> receivers = ObjectFactory.generateValues(receiver, options);
        List<Object[]> pairs = ObjectFactory.combinations(List.of(receivers, new ArrayList<>(values)), Math.max(receivers.size(), values.size()));
        calls = pairs.stream().map(pair -> new CallArguments(method, pair[0], (Object[]) pair[1])).collect(Collectors.toList());
    }

    /**
     * Runs the method over every input and waits until that is done or stopped.
     *
     * @param progress is told before each run which one it is
     * @return the runs that were made
     */
    public List<FuzzResult> run(Consumer<String> progress)
    {
        List<FuzzResult> results = new ArrayList<>();
        for (CallArguments call : calls)
        {
            progress.accept("Run " + (results.size() + 1) + " of " + calls.size());
            BranchTrackingListener branches = new BranchTrackingListener(VMExecutionService.getInstance()::isProjectClass);
            current = new IsolatedRun(call, false);
            if (stopped)
            {
                return results;
            }
            ExecutionResult result = current.execute(branches);
            if (stopped)
            {
                return results;
            }
            results.add(new FuzzResult(call, result, branches.getPathSignature(), branches.getSummary()));
        }
        return results;
    }

    /**
     * Counts the inputs there are to run.
     *
     * @return the number of runs when none is stopped
     */
    public int getRunCount()
    {
        return calls.size();
    }

    /** Ends the run that goes on and makes no more; may be called from any thread. */
    public void stop()
    {
        stopped = true;
        IsolatedRun running = current;
        if (running != null)
        {
            running.stop();
        }
    }
}
