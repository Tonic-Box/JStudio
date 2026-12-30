package com.tonic.ui.vm;

import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.VmListener;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectLoadedEvent;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectService;
import com.tonic.ui.vm.model.ExecutionResult;
import com.tonic.ui.vm.model.MethodCall;
import com.tonic.util.DescriptorParser;

import lombok.Getter;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** The shared bytecode VM over the current project's class pool, initialized on first use and shut down when another project loads; runs one execution at a time. Objects and static state live until the project's bytecode changes or the VM is reset. */
public class VMExecutionService
{

    private static final VMExecutionService INSTANCE = new VMExecutionService();

    @Getter
    private ClassPool classPool;
    private VmInstance machine;
    private long machineVersion;
    private VmInstance debugMachine;

    private final AtomicBoolean initialized = new AtomicBoolean(false);
    private final AtomicBoolean executing = new AtomicBoolean(false);

    @Getter
    private int maxCallDepth = 1000;
    @Getter
    private int maxInstructions = 10_000_000;

    private long snapshotVersion = -1;
    private ClassPool snapshotPool;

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
     * @throws IllegalStateException if no project is loaded or it was loaded without the JDK's classes
     */
    public synchronized void initialize()
    {
        if (initialized.get())
        {
            return;
        }

        ClassPool projectPool = requireProject("Load a project before initializing the VM.").getClassPool();
        if (projectPool.get("java/lang/Object") == null)
        {
            throw new IllegalStateException("The VM runs the JDK's own classes. Turn on \"Load JDK classes\" in the preferences and load the project again.");
        }
        this.classPool = projectPool;
        initialized.set(true);

        EventBus.getInstance().post(new StatusMessageEvent(this, "VM initialized with " + classPool.getClasses().size() + " classes"));
    }

    /** Interrupts any running execution, stops the debug session and drops the VM state; does nothing if not initialized. */
    public synchronized void shutdown()
    {
        if (!initialized.get())
        {
            return;
        }

        interrupt();
        machine = null;
        debugMachine = null;
        classPool = null;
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
     * Tells whether an execution is running.
     *
     * @return true while a run is in progress
     */
    public boolean isExecuting()
    {
        return executing.get();
    }

    /**
     * Runs a static method to completion, initializing the VM first if needed.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @param args the arguments, converted to VM values of the declared parameter types
     * @return the result; a failed result carrying the exception if another execution is running, the class or method is missing, the method is not static, an argument cannot be converted, or the run throws
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public ExecutionResult executeStaticMethod(String className, String methodName, String descriptor, Object... args)
    {
        return run(className, methodName, descriptor, Boolean.TRUE, null, args, null, null);
    }

    /**
     * Runs an instance method to completion on a receiver, initializing the VM first if needed.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @param receiver the instance to call on: a VM object, or a constructor, factory or field-injection spec built in the VM first
     * @param args the arguments, converted to VM values of the declared parameter types
     * @return the result; a failed result carrying the exception if another execution is running, the class or method is missing, the method is static, the receiver or an argument cannot be built, or the run throws
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public ExecutionResult executeMethod(String className, String methodName, String descriptor, Object receiver, Object... args)
    {
        return run(className, methodName, descriptor, Boolean.FALSE, receiver, args, null, null);
    }

    /**
     * Runs a static or instance method to completion with a listener attached, initializing the VM first if needed.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @param receiver null for a static method; for an instance method a VM object, or a constructor, factory or field-injection spec built in the VM first
     * @param args the arguments, converted to VM values of the declared parameter types
     * @param listener told what the run does, or null for none
     * @return the result; a failed result carrying the exception if another execution is running, the class or method is missing, the receiver does not match the method, the receiver or an argument cannot be built, or the run throws
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public ExecutionResult executeWithListener(String className, String methodName, String descriptor, Object receiver, Object[] args, VmListener listener)
    {
        return run(className, methodName, descriptor, null, receiver, args, listener, null);
    }

    /**
     * Runs a static method to completion, recording every call it makes with its arguments, return value and timing.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @param args the arguments, converted to VM values of the declared parameter types
     * @return the result with the recorded calls; a failed result carrying the exception and the calls so far if another execution is running, the class or method is missing, the method is not static, an argument cannot be converted, or the run throws
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public ExecutionResult traceStaticMethod(String className, String methodName, String descriptor, Object... args)
    {
        List<MethodCall> methodCalls = new ArrayList<>();
        return run(className, methodName, descriptor, Boolean.TRUE, null, args, new CallTraceListener(methodCalls), methodCalls);
    }

    private ExecutionResult run(String className, String methodName, String descriptor, Boolean wantStatic, Object receiver, Object[] args, VmListener listener, List<MethodCall> methodCalls)
    {
        ensureInitialized();

        if (!executing.compareAndSet(false, true))
        {
            return failure(new IllegalStateException("Another execution is in progress"), 0, methodCalls);
        }

        long startTime = System.currentTimeMillis();
        try
        {
            VmInstance vm = currentMachine();
            MethodEntry method = vm.requireMethod(className, methodName, descriptor);
            boolean isStatic = VmSupport.isStatic(method);
            if (wantStatic != null && wantStatic != isStatic)
            {
                throw new IllegalArgumentException(isStatic ? "Method is static, use executeStaticMethod instead" : "Method is not static: " + methodName);
            }

            Object[] vmArgs = arguments(vm, method, receiver, args);
            if (listener instanceof CallTraceListener)
            {
                ((CallTraceListener) listener).attach(vm);
            }
            VmRun run = vm.execute(method, listener, vmArgs);
            if (listener instanceof CallTraceListener)
            {
                ((CallTraceListener) listener).finish();
            }
            return buildExecutionResult(vm, run, method, System.currentTimeMillis() - startTime, methodCalls);
        }
        catch (Exception e)
        {
            return failure(e, System.currentTimeMillis() - startTime, methodCalls);
        }
        finally
        {
            executing.set(false);
        }
    }

    private synchronized VmInstance currentMachine()
    {
        long version = requireProject("Load a project before running code.").getBytecodeVersion();
        if (machine == null || machine.isExited() || machineVersion != version)
        {
            machine = new VmInstance(classPool, maxCallDepth, maxInstructions, true);
            machineVersion = version;
        }
        return machine;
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

    private static Object[] arguments(VmInstance vm, MethodEntry method, Object receiver, Object[] args)
    {
        boolean isStatic = VmSupport.isStatic(method);
        if (isStatic && receiver != null)
        {
            throw new IllegalArgumentException("A static method takes no receiver: " + method.getName());
        }
        if (!isStatic && receiver == null)
        {
            throw new IllegalArgumentException("An instance method needs a receiver: " + method.getName());
        }
        VmValueConverter converter = vm.getConverter();
        Object self = isStatic ? null : converter.toVm(receiver, "L" + method.getOwnerName() + ";");
        Object[] params = converter.toVmAll(args, DescriptorParser.parameterDescriptors(method.getDesc()));
        return isStatic ? params : VmValueConverter.withReceiver(self, params);
    }

    private ExecutionResult failure(Exception exception, long executionTimeMs, List<MethodCall> methodCalls)
    {
        return ExecutionResult.builder()
                .success(false)
                .exception(exception)
                .executionTimeMs(executionTimeMs)
                .methodCalls(methodCalls)
                .build();
    }

    /** Records the calls the thread of the run makes, native methods left out. */
    private static final class CallTraceListener implements VmListener
    {
        private static final int ACC_NATIVE = 0x0100;

        private final List<MethodCall> methodCalls;
        private final Deque<MethodCall> open = new ArrayDeque<>();
        private VmInstance vm;
        private ObjectInstance thread;

        CallTraceListener(List<MethodCall> methodCalls)
        {
            this.methodCalls = methodCalls;
        }

        void attach(VmInstance vm)
        {
            this.vm = vm;
        }

        @Override
        public void onEnter(MethodEntry method, int depth)
        {
            if (open.isEmpty())
            {
                thread = vm.getVm().getCurrentThread();
            }
            if (!isTraced(method))
            {
                return;
            }
            MethodCall call = new MethodCall(method.getOwnerName(), method.getName(), method.getDesc(), argumentsOf(vm.getVm().getCallStack().get(0)), VmSupport.isStatic(method), open.size());
            open.push(call);
            methodCalls.add(call);
        }

        @Override
        public void onExit(MethodEntry method, int depth, Object value)
        {
            if (isTraced(method))
            {
                close().setReturnValue(vm.getConverter().toHost(value));
            }
        }

        @Override
        public void onUnwind(MethodEntry method, int depth, ObjectInstance exception)
        {
            if (isTraced(method))
            {
                close().setExceptional(true);
            }
        }

        void finish()
        {
            while (!open.isEmpty())
            {
                close().setExceptional(true);
            }
        }

        private boolean isTraced(MethodEntry method)
        {
            return (method.getAccess() & ACC_NATIVE) == 0 && vm.getVm().getCurrentThread() == thread;
        }

        private MethodCall close()
        {
            MethodCall call = open.pop();
            call.setEndTimeNanos(System.nanoTime());
            return call;
        }

        private Object[] argumentsOf(FrameView frame)
        {
            MethodEntry method = frame.getMethod();
            List<String> types = DescriptorParser.parameterDescriptors(method.getDesc());
            Object[] args = new Object[types.size()];
            int slot = VmSupport.isStatic(method) ? 0 : 1;
            for (int i = 0; i < types.size(); i++)
            {
                String type = types.get(i);
                args[i] = vm.getConverter().toHost(frame.getLocal(slot, type));
                slot += type.equals("J") || type.equals("D") ? 2 : 1;
            }
            return args;
        }
    }

    /** Interrupts the running execution and the debug session if either is active. */
    public synchronized void interrupt()
    {
        if (machine != null)
        {
            machine.interrupt();
        }
        if (debugMachine != null)
        {
            debugMachine.interrupt();
            debugMachine.dispose();
        }
    }

    /**
     * Creates a VM of its own for a debug session on the live project, stopping the session of the VM created before, initializing this service first if needed.
     *
     * @param recursive true to step into callees, false to answer their calls with default values
     * @return the new VM
     * @throws IllegalStateException if this service is not initialized and no project is loaded
     */
    public synchronized VmInstance createDebugMachine(boolean recursive)
    {
        ensureInitialized();
        if (debugMachine != null)
        {
            debugMachine.dispose();
        }
        debugMachine = new VmInstance(classPool, maxCallDepth, maxInstructions, recursive);
        return debugMachine;
    }

    /**
     * Creates an isolated VM over a snapshot of the project's user classes, reusing the snapshot until the project's bytecode changes.
     *
     * @param recursive true for debug sessions to step into callees, false to answer their calls with default values
     * @return the new VM
     * @throws IllegalStateException if no project is loaded
     */
    public synchronized VmInstance createSnapshotInstance(boolean recursive)
    {
        ProjectModel project = requireProject("Load a project before starting a VM session.");
        long version = project.getBytecodeVersion();
        if (snapshotPool == null || snapshotVersion != version)
        {
            snapshotPool = snapshotOf(project);
            snapshotVersion = version;
        }
        return new VmInstance(snapshotPool, maxCallDepth, maxInstructions, recursive);
    }

    private static ClassPool snapshotOf(ProjectModel project)
    {
        ClassPool snapshot = project.getClassPool().overlay();
        for (ClassEntryModel entry : project.getUserClasses())
        {
            try
            {
                snapshot.loadClass(entry.getClassFile().write());
            }
            catch (Exception e)
            {
                ConsoleLogService.getInstance().warn("VM snapshot: " + entry.getClassName() + " could not be serialized and is read from the live project: " + e.getMessage());
            }
        }
        return snapshot;
    }

    /**
     * Finds a method in the VM's class pool, initializing the VM first if needed.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @return the method, or null if the class or method is not found
     * @throws IllegalStateException if the VM is not initialized and no project is loaded
     */
    public MethodEntry findMethod(String className, String methodName, String descriptor)
    {
        ensureInitialized();

        ClassFile classFile = classPool.get(className);
        if (classFile == null)
        {
            return null;
        }
        return VmSupport.findMethod(classFile, methodName, descriptor);
    }

    /**
     * Sets the call depth limit; the next run starts in a fresh VM.
     *
     * @param maxCallDepth the new limit
     */
    public synchronized void setMaxCallDepth(int maxCallDepth)
    {
        this.maxCallDepth = maxCallDepth;
        this.machine = null;
    }

    /**
     * Sets the instruction limit; the next run starts in a fresh VM.
     *
     * @param maxInstructions the new limit
     */
    public synchronized void setMaxInstructions(int maxInstructions)
    {
        this.maxInstructions = maxInstructions;
        this.machine = null;
    }

    /**
     * Describes the VM's state: initialization, execution, class count, instructions run, limits and debug session state.
     *
     * @return a multi-line status report
     */
    public String getVMStatus()
    {
        StringBuilder sb = new StringBuilder();
        sb.append("VM Status:\n");
        sb.append("  Initialized: ").append(initialized.get()).append("\n");
        sb.append("  Executing: ").append(executing.get()).append("\n");

        if (classPool != null)
        {
            sb.append("  Classes: ").append(classPool.getClasses().size()).append("\n");
        }

        VmInstance vm = machine;
        if (vm != null)
        {
            sb.append("  Instructions Run: ").append(vm.getVm().getInstructionCount()).append("\n");
        }

        sb.append("  Max Call Depth: ").append(maxCallDepth).append("\n");
        sb.append("  Max Instructions: ").append(maxInstructions).append("\n");

        VmInstance debugged = debugMachine;
        if (debugged != null)
        {
            sb.append("  Debug Session: ").append(debugged.isDebugging() ? "active" : "stopped").append("\n");
        }

        return sb.toString();
    }

    private void ensureInitialized()
    {
        if (!initialized.get())
        {
            initialize();
        }
    }

    private static ExecutionResult buildExecutionResult(VmInstance vm, VmRun run, MethodEntry method, long executionTimeMs, List<MethodCall> methodCalls)
    {
        ExecutionResult.Builder builder = ExecutionResult.builder()
                .success(run.isSuccess())
                .returnType(DescriptorParser.returnDescriptor(method.getDesc()))
                .executionTimeMs(executionTimeMs)
                .instructionsExecuted(run.getInstructionsExecuted())
                .methodCalls(methodCalls);

        if (run.isSuccess())
        {
            builder.returnValue(vm.getConverter().toHost(run.getReturnValue()));
        }
        else if (run.getOutcome().getException() != null)
        {
            builder.exception(new RuntimeException("VM Exception: " + run.getFailure()));
        }
        else
        {
            builder.exception(new IllegalStateException("Execution stopped: " + run.getFailure()));
        }
        return builder.build();
    }
}
