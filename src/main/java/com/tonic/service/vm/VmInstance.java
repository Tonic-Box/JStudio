package com.tonic.service.vm;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.yabr.analysis.execution.debug.DebugSession;
import com.tonic.yabr.analysis.execution.vm.Call;
import com.tonic.yabr.analysis.execution.vm.Execution;
import com.tonic.yabr.analysis.execution.vm.Interceptor;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Outcome;
import com.tonic.yabr.analysis.execution.vm.Vm;
import com.tonic.yabr.analysis.execution.vm.VmOptions;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Failures;
import lombok.Getter;

/** One isolated bytecode VM with its own heap and static state over a class pool, running one call at a time. It keeps the code of a class as it was when the class was first used. */
public final class VmInstance
{

    private static final long SLICE = 1_000_000;

    @Getter
    private final ClassPool classPool;
    @Getter
    private final Vm vm;
    @Getter
    private final VmValueConverter converter;
    @Getter
    private final VmLimits limits;
    private final boolean recursive;
    private volatile boolean stopped;
    private boolean stubbing;
    @Getter
    private boolean exited;

    /**
     * Creates a VM with a fresh heap over the given class pool.
     *
     * @param classPool the classes the VM resolves against
     * @param limits how far every run may go
     * @param recursive true to run the methods a method calls, false to answer its calls with the default value of the return type
     */
    public VmInstance(ClassPool classPool, VmLimits limits, boolean recursive)
    {
        VmOptions options = new VmOptions(classPool).maxCallDepth(limits.getCallDepth()).verify(false);
        if (!recursive)
        {
            options.interceptor(new CallStubs());
        }
        this.classPool = classPool;
        this.vm = new Vm(options);
        this.converter = new VmValueConverter(this);
        this.limits = limits;
        this.recursive = recursive;
    }

    /**
     * Finds a method in this VM's class pool.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @return the method, or null if the class or method is not found
     */
    public MethodEntry findMethod(String className, String methodName, String descriptor)
    {
        ClassFile classFile = classPool.get(className);
        return classFile == null ? null : VmSupport.findMethod(classFile, methodName, descriptor);
    }

    /**
     * Finds a method in this VM's class pool that has to be there.
     *
     * @param className the class's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @return the method
     * @throws IllegalArgumentException if the class or method is not found
     */
    public MethodEntry requireMethod(String className, String methodName, String descriptor)
    {
        ClassFile classFile = classPool.get(className);
        if (classFile == null)
        {
            throw new IllegalArgumentException("Class not found: " + className);
        }
        MethodEntry method = VmSupport.findMethod(classFile, methodName, descriptor);
        if (method == null)
        {
            throw new IllegalArgumentException("Method not found: " + className + "." + methodName + (descriptor != null ? descriptor : ""));
        }
        return method;
    }

    /**
     * Makes the arguments of a call, runs it and collects what the user sees of it.
     *
     * @param call the method and its arguments
     * @param listener told what the method does, or null for none
     * @return the result, a failed one if an argument could not be made
     */
    public ExecutionResult run(CallArguments call, RunListener listener)
    {
        int printed = vm.getStandardOutput().length;
        int errors = vm.getStandardError().length;
        ExecutionResult.ExecutionResultBuilder result = ExecutionResult.builder().returnType(DescriptorParser.returnDescriptor(call.getMethod().getDesc()));
        try
        {
            MethodEntry method = requireMethod(call.getMethod().getOwnerName(), call.getMethod().getName(), call.getMethod().getDesc());
            VmRun run = execute(method, listener, call.toVm(this));
            result.returnValue(converter.toHost(run.getReturnValue())).failure(run.getFailure()).thrownClass(run.getThrownClass());
            result.executionTimeMs(run.getMilliseconds()).instructionsExecuted(run.getInstructionsExecuted());
        }
        catch (RuntimeException e)
        {
            result.failure(Failures.describe(e));
        }
        return result.standardOutput(textAfter(vm.getStandardOutput(), printed)).standardError(textAfter(vm.getStandardError(), errors)).build();
    }

    private static String textAfter(byte[] printed, int start)
    {
        return new String(printed, start, printed.length - start, StandardCharsets.UTF_8);
    }

    /**
     * Runs a method until it finishes, reaches a limit or is stopped, with its calls answered by default values if this VM does so.
     *
     * @param method a method of this VM's class pool
     * @param listener told what the method does, or null for none
     * @param args VM values, the receiver first for an instance method
     * @return how the run ended
     */
    public VmRun execute(MethodEntry method, RunListener listener, Object... args)
    {
        Execution call = vm.start(method, args);
        if (listener != null)
        {
            listener.onStart(this, method);
        }
        vm.setListener(listener);
        stubbing = !recursive;
        try
        {
            VmRun run = finish(call);
            if (listener != null)
            {
                listener.onEnd(run);
            }
            return run;
        }
        finally
        {
            stubbing = false;
            vm.setListener(null);
        }
    }

    VmRun executeHelper(MethodEntry method, Object... args)
    {
        return finish(vm.start(method, args));
    }

    private VmRun finish(Execution call)
    {
        long before = vm.getInstructionCount();
        long start = System.nanoTime();
        Outcome outcome;
        do
        {
            outcome = call.resume(Math.min(SLICE, limits.getInstructions() - (vm.getInstructionCount() - before)));
        }
        while (!stopped && outcome.getStatus() == Outcome.Status.INSTRUCTION_LIMIT && vm.getInstructionCount() - before < limits.getInstructions());
        if (!outcome.isFinished())
        {
            call.abandon();
        }
        exited |= outcome.getStatus() == Outcome.Status.EXITED;
        return new VmRun(outcome, vm.getInstructionCount() - before, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), failureOf(outcome));
    }

    /**
     * Prepares a debug session on a method; nothing runs until the session is resumed or stepped.
     *
     * @param method a method of this VM's class pool
     * @param mostInstructions the number of instructions after which the program stops without having reached anything
     * @param args the arguments, the receiver first for an instance method, converted to VM values of the declared types
     * @return the session
     * @throws IllegalArgumentException if an argument cannot be converted
     */
    DebugSession startDebugSession(MethodEntry method, long mostInstructions, Object... args)
    {
        Object[] values = converter.toVmAll(args, VmSupport.argumentTypes(method));
        DebugSession session = new DebugSession(vm);
        session.setMaxInstructions(mostInstructions);
        session.start(method, values);
        stubbing = !recursive;
        return session;
    }

    /** Stops the running call, and any that is started later, at the next opportunity; may be called from any thread. */
    public void stop()
    {
        stopped = true;
        vm.interrupt();
    }

    /** Stops the running call at the next opportunity; may be called from any thread. */
    public void interrupt()
    {
        vm.interrupt();
    }

    /**
     * Formats a VM value for display.
     *
     * @param value a boxed primitive, a VM object or null
     * @return the value as Java writes it, a string in quotes, or the class and identity hash of another object
     */
    public String describe(Object value)
    {
        if (value instanceof Long)
        {
            return value + "L";
        }
        if (value instanceof Float)
        {
            return value + "f";
        }
        if (value instanceof ObjectInstance && "java/lang/String".equals(((ObjectInstance) value).getClassName()))
        {
            return '"' + vm.stringValue((ObjectInstance) value) + '"';
        }
        return String.valueOf(value);
    }

    /**
     * Says why an outcome is not a normal return.
     *
     * @param outcome the outcome of a call in this VM
     * @return the exception with its trace or the reason the VM stopped, or null for a normal return
     */
    public String failureOf(Outcome outcome)
    {
        switch (outcome.getStatus())
        {
            case RETURNED:
                return null;
            case THREW:
                return vm.describe(outcome.getException());
            case INSTRUCTION_LIMIT:
                return stopped ? "stopped" : "stopped at the limit of " + limits.getInstructions() + " instructions";
            case INTERRUPTED:
                return "stopped";
            case DEADLOCK:
                return "every thread waits for another one";
            case EXITED:
                return "the program exited with status " + outcome.getExitCode();
            default:
                return "paused";
        }
    }

    private final class CallStubs implements Interceptor
    {
        @Override
        public Object intercept(Call call)
        {
            if (!stubbing)
            {
                return PROCEED;
            }
            String descriptor = call.getDescriptor();
            return defaultValue(descriptor.startsWith("(") ? DescriptorParser.returnDescriptor(descriptor) : descriptor);
        }

        @Override
        public boolean runsInitializer(String className)
        {
            return !stubbing;
        }
    }

    private static Object defaultValue(String type)
    {
        switch (type.charAt(0))
        {
            case 'L':
            case '[':
            case 'V':
                return null;
            default:
                return VmValueConverter.narrow(0, type.charAt(0));
        }
    }
}
