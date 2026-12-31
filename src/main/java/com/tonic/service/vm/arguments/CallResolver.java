package com.tonic.service.vm.arguments;

import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import com.tonic.service.vm.VmSupport;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Finds the static method a typed call means, choosing among methods of one name by the types of the arguments as Java does. */
public final class CallResolver
{

    private static final String WIDENING = "IJFD";
    private static final int NO_MATCH = Integer.MAX_VALUE;
    private static final int NARROWED = 5;
    private static final int GENERAL_TYPE = 6;
    private static final int BOXED = 7;

    private CallResolver()
    {
    }

    /**
     * Resolves a call.
     *
     * @param pool the classes to look in
     * @param className the class's internal name, with slashes
     * @param methodName the method's name
     * @param arguments the arguments as typed
     * @return the method with its arguments
     * @throws ValueParseException if an argument is not a value, or not exactly one static method fits
     */
    public static CallArguments resolve(ClassPool pool, String className, String methodName, List<String> arguments) throws ValueParseException
    {
        for (String argument : arguments)
        {
            requireValue(argument);
        }

        List<MethodEntry> named = findMethods(pool, className, methodName);
        List<MethodEntry> best = new ArrayList<>();
        int bestCost = NO_MATCH;
        for (MethodEntry method : named)
        {
            int cost = VmSupport.isStatic(method) ? cost(method, arguments) : NO_MATCH;
            if (cost < bestCost)
            {
                best.clear();
                bestCost = cost;
            }
            if (cost != NO_MATCH && cost == bestCost)
            {
                best.add(method);
            }
        }
        if (best.size() != 1)
        {
            throw new ValueParseException(explain(methodName, named, best));
        }
        return new CallArguments(best.get(0), null, read(best.get(0), arguments));
    }

    private static void requireValue(String argument) throws ValueParseException
    {
        if (!argument.equals("null") && !argument.startsWith("{") && !argument.startsWith("\""))
        {
            ValueParser.literalType(argument);
        }
    }

    private static List<MethodEntry> findMethods(ClassPool pool, String className, String methodName) throws ValueParseException
    {
        ClassFile type = pool.get(className);
        if (type == null)
        {
            throw new ValueParseException("Class not found: " + className.replace('/', '.'));
        }
        List<MethodEntry> methods = new ArrayList<>();
        while (type != null && methods.isEmpty())
        {
            type.getMethods().stream().filter(method -> method.getName().equals(methodName)).forEach(methods::add);
            type = type.getSuperClassName() == null ? null : pool.get(type.getSuperClassName());
        }
        if (methods.isEmpty())
        {
            throw new ValueParseException(className.replace('/', '.') + " has no method " + methodName);
        }
        return methods;
    }

    private static String explain(String methodName, List<MethodEntry> named, List<MethodEntry> best)
    {
        if (!best.isEmpty())
        {
            return "Several methods fit: " + describe(best);
        }
        if (named.stream().noneMatch(VmSupport::isStatic))
        {
            return methodName + " is called on an object. Use Execute Method, which lets you say how the object is made";
        }
        return "The arguments do not fit " + describe(named.stream().filter(VmSupport::isStatic).collect(Collectors.toList()));
    }

    private static String describe(List<MethodEntry> methods)
    {
        return methods.stream().map(method -> method.getName() + "(" + DescriptorParser.formatMethodParams(method.getDesc()) + ")").collect(Collectors.joining(", "));
    }

    private static Object[] read(MethodEntry method, List<String> arguments) throws ValueParseException
    {
        List<String> types = DescriptorParser.parameterDescriptors(method.getDesc());
        Object[] values = new Object[types.size()];
        for (int i = 0; i < values.length; i++)
        {
            values[i] = ValueParser.parse(arguments.get(i), types.get(i));
        }
        return values;
    }

    private static int cost(MethodEntry method, List<String> arguments)
    {
        List<String> types = DescriptorParser.parameterDescriptors(method.getDesc());
        if (types.size() != arguments.size())
        {
            return NO_MATCH;
        }
        int total = 0;
        for (int i = 0; i < types.size(); i++)
        {
            int cost = cost(arguments.get(i), types.get(i));
            if (cost == NO_MATCH)
            {
                return NO_MATCH;
            }
            total += cost;
        }
        return total;
    }

    private static int cost(String argument, String type)
    {
        try
        {
            ValueParser.parse(argument, type);
            if (argument.equals("null") || argument.startsWith("{"))
            {
                return 0;
            }
            boolean text = argument.startsWith("\"");
            if (text || type.equals("Ljava/lang/String;"))
            {
                return !text ? NO_MATCH : type.equals("Ljava/lang/String;") ? 0 : GENERAL_TYPE;
            }
            return cost(ValueParser.literalType(argument), type);
        }
        catch (ValueParseException e)
        {
            return NO_MATCH;
        }
    }

    private static int cost(char literal, String type)
    {
        String unboxed = TypeNames.unboxed(type);
        if (type.length() > 1)
        {
            return unboxed == null ? BOXED + GENERAL_TYPE : unboxed.charAt(0) == literal ? BOXED : NO_MATCH;
        }
        char wanted = type.charAt(0);
        if (wanted == literal)
        {
            return 0;
        }
        if (literal == 'Z' || wanted == 'Z')
        {
            return NO_MATCH;
        }
        int distance = WIDENING.indexOf(wanted) - WIDENING.indexOf(literal);
        return WIDENING.indexOf(wanted) >= 0 && distance > 0 ? distance : NARROWED;
    }
}
