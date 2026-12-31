package com.tonic.service.vm.testgen;

import com.tonic.service.vm.arguments.CallArguments;
import com.tonic.service.vm.model.ExecutionResult;
import com.tonic.util.DescriptorParser;
import com.tonic.live.value.ValueParser;
import java.util.Arrays;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** One run of a fuzzed method: what it was called with, how it ended and which branches it took. */
@Getter
@AllArgsConstructor
public final class FuzzResult
{

    private static final int LONGEST_VALUE = 40;
    private static final int LARGE = 1_000_000;
    private static final int LENGTH_STEP = 10;

    private final CallArguments call;
    private final ExecutionResult result;
    private final String branchPath;
    private final String branchSummary;

    /**
     * Describes what the method was called with.
     *
     * @return the object, if there is one, and the arguments
     */
    public String describeInputs()
    {
        String arguments = Arrays.stream(call.getValues()).map(value -> ValueParser.describe(value, LONGEST_VALUE)).collect(Collectors.joining(", ", "(", ")"));
        return call.getReceiver() == null ? arguments : call.getReceiver() + ": " + arguments;
    }

    /**
     * Describes how the method ended.
     *
     * @return what it returned, the class of what it threw, or why it did not finish
     */
    public String describeOutcome()
    {
        if (result.getThrownClass() != null)
        {
            return "Throws " + DescriptorParser.extractSimpleName(result.getThrownClass());
        }
        return (result.isSuccess() ? "Returns " : "Failed: ") + result.getSummary();
    }

    /**
     * Tells runs apart by the branches they took and the kind of outcome.
     *
     * @return a key that is equal for runs that are alike
     */
    public String getOutcomeKey()
    {
        return branchPath + "|" + kindOfOutcome();
    }

    private String kindOfOutcome()
    {
        Object value = result.getReturnValue();
        if (!result.isSuccess())
        {
            return "failed " + (result.getThrownClass() != null ? result.getThrownClass() : result.getSummary());
        }
        if (value instanceof Number)
        {
            return kindOfNumber(((Number) value).doubleValue());
        }
        if (value instanceof String)
        {
            return "text " + (((String) value).length() + LENGTH_STEP - 1) / LENGTH_STEP;
        }
        return value == null || value instanceof Boolean ? String.valueOf(value) : value.getClass().getSimpleName();
    }

    private static String kindOfNumber(double number)
    {
        if (number == 0 || Math.abs(number) == 1 || Double.isNaN(number))
        {
            return String.valueOf(number);
        }
        return number < 0 ? "negative" : number > LARGE ? "large" : "positive";
    }
}
