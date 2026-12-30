package com.tonic.ui.vm;

import com.tonic.yabr.analysis.execution.debug.DebugSession;
import com.tonic.yabr.analysis.execution.vm.Call;
import com.tonic.yabr.analysis.execution.vm.Execution;
import com.tonic.yabr.analysis.execution.vm.Interceptor;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Outcome;
import com.tonic.yabr.analysis.execution.vm.Vm;
import com.tonic.yabr.analysis.execution.vm.VmListener;
import com.tonic.yabr.analysis.execution.vm.VmOptions;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.DescriptorParser;
import lombok.Getter;

/** One isolated bytecode VM with its own heap and static state over a class pool, running one call at a time and driving at most one debug session. It keeps the code of a class as it was when the class was first used. */
public final class VmInstance
{

    @Getter
    private final ClassPool classPool;
    @Getter
    private final Vm vm;
    @Getter
    private final VmValueConverter converter;
    private final int maxInstructions;
    private final boolean recursive;
    private boolean stubbing;
    private DebugSession debugSession;
    @Getter
    private boolean exited;

    /**
     * Creates a VM with a fresh heap over the given class pool.
     *
     * @param classPool the classes the VM resolves against
     * @param maxCallDepth the call depth limit for every run
     * @param maxInstructions the instruction limit for every run
     * @param recursive true for debug sessions to step into callees, false to answer their calls with the default value of the return type
     */
    public VmInstance(ClassPool classPool, int maxCallDepth, int maxInstructions, boolean recursive)
    {
        VmOptions options = new VmOptions(classPool).maxCallDepth(maxCallDepth).verify(false);
        if (!recursive)
        {
            options.interceptor(new CallStubs());
        }
        this.classPool = classPool;
        this.vm = new Vm(options);
        this.converter = new VmValueConverter(this);
        this.maxInstructions = maxInstructions;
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
     * Runs a method until it finishes or reaches the instruction limit.
     *
     * @param method a method of this VM's class pool
     * @param listener told what the method does, or null for none
     * @param args VM values, the receiver first for an instance method
     * @return how the run ended
     */
    public VmRun execute(MethodEntry method, VmListener listener, Object... args)
    {
        vm.setListener(listener);
        try
        {
            Execution call = vm.start(method, args);
            long before = vm.getInstructionCount();
            Outcome outcome = call.resume(maxInstructions);
            if (!outcome.isFinished())
            {
                call.abandon();
            }
            exited |= outcome.getStatus() == Outcome.Status.EXITED;
            return new VmRun(outcome, vm.getInstructionCount() - before, failureOf(outcome));
        }
        finally
        {
            vm.setListener(null);
        }
    }

    /**
     * Prepares a debug session on a method, stopping any session still running; nothing runs until the session is resumed or stepped.
     *
     * @param method a method of this VM's class pool
     * @param args the arguments, the receiver first for an instance method, converted to VM values of the declared types
     * @return the session
     * @throws IllegalArgumentException if an argument cannot be converted
     */
    public DebugSession startDebugSession(MethodEntry method, Object... args)
    {
        dispose();
        Object[] values = converter.toVmAll(args, VmSupport.argumentTypes(method));
        DebugSession session = new DebugSession(vm);
        session.setMaxInstructions(maxInstructions);
        session.start(method, values);
        stubbing = !recursive;
        debugSession = session;
        return session;
    }

    /**
     * Tells whether this VM has a debug session that was not stopped.
     *
     * @return true from the start of a session until it is disposed of
     */
    public boolean isDebugging()
    {
        return debugSession != null;
    }

    /** Asks a running call to stop at the next opportunity; may be called from any thread. */
    public void interrupt()
    {
        vm.interrupt();
    }

    /** Stops the current debug session if there is one and forgets it. */
    public void dispose()
    {
        if (debugSession != null)
        {
            debugSession.stop();
            debugSession = null;
        }
        stubbing = false;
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
                return "stopped after " + maxInstructions + " instructions";
            case EXITED:
                return "the program exited with status " + outcome.getExitCode();
            default:
                return outcome.getStatus().name().toLowerCase();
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
