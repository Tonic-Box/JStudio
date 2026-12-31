package com.tonic.service.vm.testgen;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.live.value.ValueParser;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.service.vm.model.MethodCall;
import com.tonic.yabr.parser.MethodEntry;
import java.util.Arrays;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** A call to repeat in a test, with the outcome it had in the VM. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class TestCase
{

    private static final int LONGEST_VALUE = 40;

    private final String ownerClass;
    private final String methodName;
    private final String descriptor;
    private final Object receiver;
    private final Object[] arguments;
    private final String thrownClass;
    private final Object returnValue;

    /**
     * Creates a test case from a run.
     *
     * @param call what was run
     * @param result how it ended
     * @return the test case
     * @throws IllegalArgumentException if the method neither returned nor threw
     */
    public static TestCase of(CallArguments call, ExecutionResult result)
    {
        if (!result.isSuccess() && result.getThrownClass() == null)
        {
            throw new IllegalArgumentException("the method did not finish: " + result.getSummary());
        }
        MethodEntry method = call.getMethod();
        return new TestCase(method.getOwnerName(), method.getName(), method.getDesc(), call.getReceiver(), call.getValues(), result.getThrownClass(), result.getReturnValue());
    }

    /**
     * Creates a test case from a call in a trace.
     *
     * @param call the call
     * @return the test case
     * @throws IllegalArgumentException if the call did not finish or was made on an object, which a trace does not record
     */
    public static TestCase of(MethodCall call)
    {
        if (!call.isStaticMethod())
        {
            throw new IllegalArgumentException("a trace does not record the object " + call.getMethodName() + " was called on, so the call cannot be repeated");
        }
        if (call.isExceptional() && call.getThrownClass() == null)
        {
            throw new IllegalArgumentException("the call did not finish");
        }
        return new TestCase(call.getOwnerClass(), call.getMethodName(), call.getDescriptor(), null, call.getArguments(), call.getThrownClass(), call.getReturnValue());
    }

    boolean isStatic()
    {
        return receiver == null;
    }

    @Override
    public String toString()
    {
        return methodName + Arrays.stream(arguments).map(argument -> ValueParser.describe(argument, LONGEST_VALUE)).collect(Collectors.joining(", ", "(", ")"));
    }
}
