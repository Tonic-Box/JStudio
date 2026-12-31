package com.tonic.service.vm.model;

import com.tonic.live.value.ValueParser;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

/** How a method run in a VM ended: what it returned or why it did not, what it printed and what it took. */
@Getter
@Builder(toBuilder = true)
public final class ExecutionResult
{

    private static final int LONGEST_VALUE = 200;

    private final Object returnValue;
    private final String returnType;
    private final String failure;
    private final String thrownClass;
    private final long executionTimeMs;
    private final long instructionsExecuted;
    @Builder.Default
    private final String standardOutput = "";
    @Builder.Default
    private final String standardError = "";
    @Builder.Default
    private final List<MethodCall> methodCalls = List.of();
    private final boolean traceCut;

    /**
     * Creates the result of a method that could not be run.
     *
     * @param reason why not, for the user
     * @return the failed result
     */
    public static ExecutionResult notRun(String reason)
    {
        return builder().failure(reason).build();
    }

    /**
     * Tells whether the method returned.
     *
     * @return false when it threw, was stopped or could not be run
     */
    public boolean isSuccess()
    {
        return failure == null;
    }

    /**
     * Formats what the method returned or the first line of why it did not.
     *
     * @return the value as Java writes it, void, or the reason
     */
    public String getSummary()
    {
        if (!isSuccess())
        {
            return failure.lines().findFirst().orElse("failed");
        }
        return "V".equals(returnType) ? "void" : ValueParser.describe(returnValue, LONGEST_VALUE);
    }

    /**
     * Formats what the run took.
     *
     * @return text such as "Time: 12ms, Instructions: 400"
     */
    public String getFormattedStatistics()
    {
        return "Time: " + executionTimeMs + "ms, Instructions: " + instructionsExecuted;
    }
}
