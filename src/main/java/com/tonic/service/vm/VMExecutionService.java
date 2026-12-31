package com.tonic.service.vm;

import com.tonic.yabr.parser.ClassPool;
import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;


import java.util.concurrent.atomic.AtomicBoolean;

/** The shared bytecode VM over the current project's class pool, initialized on first use and shut down when another project loads; runs one execution at a time. Objects and static state live until the project's bytecode changes or the VM is reset. */
public class VMExecutionService
{

    private static final VMExecutionService INSTANCE = new VMExecutionService();

    private VmInstance machine;
    private long machineVersion;

    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private final AtomicBoolean executing = new AtomicBoolean(false);

    private VMExecutionService()
    {
        EventBus.getInstance().register(ProjectLoadedEvent.class, this::onProjectLoaded);
    }

    private void onProjectLoaded(ProjectLoadedEvent event)
    {
        if (initialized.get())
        {
            shutdown();
        }
    }

    /** @return the single service instance */
    public static VMExecutionService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Binds the VM to the current project's class pool; does nothing if already initialized.
     *
     * @throws IllegalStateException if no project is loaded
     */
    public synchronized void initialize()
    {
        if (initialized.get())
        {
            return;
        }

        ClassPool classPool = getClassPool();
        initialized.set(true);

        EventBus.getInstance().post(new StatusMessageEvent(this, "VM initialized with " + classPool.getClasses().size() + " classes"));
    }

    /** Interrupts any running execution and drops the VM state; does nothing if not initialized. */
    public synchronized void shutdown()
    {
        if (!initialized.get())
        {
            return;
        }

        if (machine != null)
        {
            machine.stop();
        }
        machine = null;
        initialized.set(false);

        EventBus.getInstance().post(new StatusMessageEvent(this, "VM shutdown"));
    }

    /**
     * Shuts the VM down and initializes it again with a fresh heap.
     *
     * @throws IllegalStateException if no project is loaded
     */
    public synchronized void reset()
    {
        shutdown();
        initialize();
    }

    /**
     * Tells whether the VM is initialized.
     *
     * @return true once initialized and until shut down
     */
    public boolean isInitialized()
    {
        return initialized.get();
    }

    /**
     * Runs a method to completion in the shared VM, initializing it first if needed.
     *
     * @param call the method and its arguments
     * @return the result; a failed one if another execution is running, an argument cannot be made, or the method throws
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public ExecutionResult execute(CallArguments call)
    {
        ensureInitialized();
        if (!executing.compareAndSet(false, true))
        {
            return ExecutionResult.notRun("Another execution is in progress");
        }
        try
        {
            return currentMachine().run(call, null);
        }
        finally
        {
            executing.set(false);
        }
    }

    private synchronized VmInstance currentMachine()
    {
        long version = requireProject("Load a project before running code.").getBytecodeVersion();
        VmLimits limits = VmLimits.saved();
        if (machine == null || machine.isExited() || machineVersion != version || !machine.getLimits().equals(limits))
        {
            machine = new VmInstance(getClassPool(), limits, true);
            machineVersion = version;
        }
        return machine;
    }

    /**
     * Returns the class pool the VM runs the classes of.
     *
     * @return the current project's pool
     * @throws IllegalStateException if no project is loaded
     */
    public ClassPool getClassPool()
    {
        return requireProject("Load a project before running code.").getClassPool();
    }

    private static ProjectModel requireProject(String advice)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null || project.getClassPool() == null)
        {
            throw new IllegalStateException("No project loaded. " + advice);
        }
        return project;
    }

    /**
     * Tells whether a class belongs to the project and not to the JDK or a library.
     *
     * @param className the class's internal name, with slashes
     * @return true for a class of the project's own
     */
    public boolean isProjectClass(String className)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        return project != null && project.isUserClass(className);
    }

    /** Stops the running execution at the next opportunity; a debugged method goes on. */
    public synchronized void interrupt()
    {
        if (executing.get() && machine != null)
        {
            machine.interrupt();
        }
    }

    /**
     * Describes the VM's state: initialization, execution, class count, instructions run and limits.
     *
     * @return a multi-line status report
     */
    public String getVMStatus()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("VM Status:\n");
        sb.append("  Initialized: ").append(initialized.get()).append("\n");
        sb.append("  Executing: ").append(executing.get()).append("\n");

        if (initialized.get())
        {
            sb.append("  Classes: ").append(getClassPool().getClasses().size()).append("\n");
        }

        VmInstance vm = machine;
        if (vm != null)
        {
            sb.append("  Instructions Run: ").append(vm.getVm().getInstructionCount()).append("\n");
        }

        VmLimits limits = VmLimits.saved();
        sb.append("  Max Call Depth: ").append(limits.getCallDepth()).append("\n");
        sb.append("  Max Instructions: ").append(limits.getInstructions()).append("\n");

        return sb.toString();
    }

    private void ensureInitialized()
    {
        if (!initialized.get())
        {
            initialize();
        }
    }
}
