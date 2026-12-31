package com.tonic.service.vm.arguments;

import com.tonic.live.value.ValueParser;
import com.tonic.util.DescriptorParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Turns specs into the values to pass. Objects come back as descriptions of how to make them, which every VM follows itself. */
public final class ObjectFactory
{

    private static final FuzzOptions ONE_VALUE = new FuzzOptions(1, true, false, true);
    private static final int COMBINATIONS_PER_ITERATION = 3;
    private static final int ATTEMPTS_PER_COMBINATION = 10;

    private ObjectFactory()
    {
    }

    /**
     * Gives the one value of a spec that does not fuzz, or else the first one tried.
     *
     * @param spec the spec
     * @return the value
     * @throws IllegalArgumentException if the spec does not say how to make the object
     */
    public static Object valueOf(ParamSpec spec)
    {
        return generateValues(spec, ONE_VALUE).get(0);
    }

    /**
     * Gives the values of a spec.
     *
     * @param spec the spec
     * @param options what is tried where the spec fuzzes
     * @return at least one value
     * @throws IllegalArgumentException if the spec does not say how to make the object
     */
    public static List<Object> generateValues(ParamSpec spec, FuzzOptions options)
    {
        switch (spec.getMode())
        {
            case FIXED:
                return Collections.singletonList(spec.getFixedValue());
            case FUZZ:
                return FuzzValues.of(spec.getTypeDescriptor(), options);
            case OBJECT_SPEC:
                if (spec.getNestedObjectSpec() == null)
                {
                    throw new IllegalArgumentException("Choose how to make " + spec.getName());
                }
                return generateObjects(spec.getNestedObjectSpec(), options);
            default:
                return Collections.singletonList(null);
        }
    }

    /**
     * Gives the argument lists of a call.
     *
     * @param arguments the specs of its parameters
     * @param options what is tried where the specs fuzz
     * @return at least one list; all values of a single parameter, or else a limited number of combinations
     * @throws IllegalArgumentException if a spec does not say how to make an object
     */
    public static List<Object[]> generateArguments(List<ParamSpec> arguments, FuzzOptions options)
    {
        if (arguments.isEmpty())
        {
            return Collections.singletonList(new Object[0]);
        }
        List<List<Object>> values = arguments.stream().map(argument -> generateValues(argument, options)).collect(Collectors.toList());
        return combinations(values, Math.max(options.getIterations() * COMBINATIONS_PER_ITERATION, values.size() == 1 ? values.get(0).size() : 1));
    }

    private static List<Object> generateObjects(ObjectSpec spec, FuzzOptions options)
    {
        switch (spec.getMode())
        {
            case CONSTRUCTOR:
                return generateArguments(spec.getArguments(), options).stream().map(arguments -> new ConstructorCall(spec.getTypeName(), spec.getMethodDescriptor(), arguments)).collect(Collectors.toList());
            case FACTORY_METHOD:
                return generateArguments(spec.getArguments(), options).stream().map(arguments -> new FactoryCall(spec.getTypeName(), spec.getMethodName(), spec.getMethodDescriptor(), arguments)).collect(Collectors.toList());
            case FIELD_INJECTION:
                List<String> names = new ArrayList<>(spec.getFields().keySet());
                return generateArguments(new ArrayList<>(spec.getFields().values()), options).stream().map(values -> new FieldInjection(spec.getTypeName(), byName(names, values))).collect(Collectors.toList());
            case TEMPLATE:
                return generateObjects(ObjectTemplateManager.getInstance().getTemplate(spec.getTemplateName()).getSpec(), options);
            default:
                return Collections.singletonList(null);
        }
    }

    private static Map<String, Object> byName(List<String> names, Object[] values)
    {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i++)
        {
            fields.put(names.get(i), values[i]);
        }
        return fields;
    }

    /**
     * Combines one value of each list: all combinations when they are few enough, or else different ones picked at random.
     *
     * @param valueLists the values for each position; an empty list counts as null alone
     * @param maxCombos the most combinations wanted
     * @return the combinations
     */
    public static List<Object[]> combinations(List<List<Object>> valueLists, int maxCombos)
    {
        List<List<Object>> lists = valueLists.stream().map(values -> values.isEmpty() ? Collections.singletonList(null) : values).collect(Collectors.toList());
        long total = lists.stream().mapToLong(List::size).reduce(1, (count, size) -> Math.min(count * size, Integer.MAX_VALUE));
        return total <= maxCombos ? allCombinations(lists, (int) total) : randomCombinations(lists, maxCombos);
    }

    private static List<Object[]> allCombinations(List<List<Object>> lists, int total)
    {
        List<Object[]> result = new ArrayList<>();
        for (int i = 0; i < total; i++)
        {
            Object[] combination = new Object[lists.size()];
            int rest = i;
            for (int position = lists.size() - 1; position >= 0; position--)
            {
                List<Object> values = lists.get(position);
                combination[position] = values.get(rest % values.size());
                rest /= values.size();
            }
            result.add(combination);
        }
        return result;
    }

    private static List<Object[]> randomCombinations(List<List<Object>> lists, int count)
    {
        Random random = ThreadLocalRandom.current();
        List<Object[]> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (long attempts = 0; result.size() < count && attempts < (long) count * ATTEMPTS_PER_COMBINATION; attempts++)
        {
            Object[] combination = lists.stream().map(values -> values.get(random.nextInt(values.size()))).toArray();
            if (seen.add(Arrays.deepToString(combination)))
            {
                result.add(combination);
            }
        }
        return result;
    }

    private static String describeCall(String call, Object[] args)
    {
        return call + "(" + Arrays.stream(args).map(ValueParser::describe).collect(Collectors.joining(", ")) + ")";
    }

    /** An object made by a constructor. */
    @Getter
    @AllArgsConstructor
    public static final class ConstructorCall
    {

        private final String typeName;
        private final String descriptor;
        private final Object[] args;

        @Override
        public String toString()
        {
            return describeCall("new " + DescriptorParser.extractSimpleName(typeName), args);
        }
    }

    /** An object a static method of its class returns. */
    @Getter
    @AllArgsConstructor
    public static final class FactoryCall
    {

        private final String typeName;
        private final String methodName;
        private final String descriptor;
        private final Object[] args;

        @Override
        public String toString()
        {
            return describeCall(DescriptorParser.extractSimpleName(typeName) + "." + methodName, args);
        }
    }

    /** An object no constructor ran for, with some of its fields set. */
    @Getter
    @AllArgsConstructor
    public static final class FieldInjection
    {

        private final String typeName;
        private final Map<String, Object> fieldValues;

        @Override
        public String toString()
        {
            return DescriptorParser.extractSimpleName(typeName) + fieldValues.entrySet().stream().map(field -> field.getKey() + "=" + ValueParser.describe(field.getValue())).collect(Collectors.joining(", ", "{", "}"));
        }
    }
}
