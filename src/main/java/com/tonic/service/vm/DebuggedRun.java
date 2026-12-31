package com.tonic.service.vm;

import com.tonic.model.ProjectModel;
import com.tonic.service.debug.DebugService;
import com.tonic.service.debug.DebugSession;
import com.tonic.service.debug.DebugTarget.Move;
import com.tonic.service.live.LiveNames;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.MethodEntry;

/** One run of a method under the debugger, in a VM of its own that keeps the code and the names the project has when it starts. */
public final class DebuggedRun
{
    private final CallArguments call;
    private final LiveNames names;
    private final VmInstance machine;

    /**
     * Prepares a run with the saved call depth.
     *
     * @param project the project that has the method
     * @param call the method and its arguments
     * @param stubbed true to answer the calls the method makes with default values, false to run them
     */
    public DebuggedRun(ProjectModel project, CallArguments call, boolean stubbed)
    {
        this.call = call;
        this.names = new LiveNames(project);
        this.machine = new VmInstance(new ProgramClasses(names), VmLimits.saved(), !stubbed);
    }

    /**
     * Makes the arguments, which can run code of the project, and hands the method to the debugger, which stops in front of its first instruction.
     *
     * @return the session
     * @throws IllegalArgumentException if the method has no code or cannot be called with the arguments
     * @throws IllegalStateException if an argument could not be made
     */
    public DebugSession start()
    {
        MethodEntry given = call.getMethod();
        MethodEntry method = machine.requireMethod(given.getOwnerName(), given.getName(), given.getDesc());
        String title = DescriptorParser.extractSimpleName(method.getOwnerName()) + "." + method.getName();
        VmTarget target = new VmTarget(title, names, machine, method, call.toVm(machine), Long.MAX_VALUE);
        return DebugService.getInstance().open(target, names, Move.INSTRUCTION);
    }

    /** Stops making the arguments; may be called from any thread. */
    public void stop()
    {
        machine.stop();
    }
}
