package com.tonic.service.vm.arguments;

import com.tonic.live.value.TypeNames;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/** What to pass for one parameter, field or receiver: a typed value, the values fuzzing tries, a described object or null. */
@Getter
public final class ParamSpec
{

    private static final int ACC_ABSTRACT = 0x0400;
    private static final String CONSTRUCTOR = "<init>";

    private final String name;
    private final String typeDescriptor;
    private final ValueMode mode;
    private final Object fixedValue;
    private final ObjectSpec nestedObjectSpec;

    private ParamSpec(String name, String typeDescriptor, ValueMode mode, Object fixedValue, ObjectSpec nestedObjectSpec)
    {
        this.name = name;
        this.typeDescriptor = typeDescriptor;
        this.mode = mode;
        this.fixedValue = fixedValue;
        this.nestedObjectSpec = nestedObjectSpec;
    }

    /**
     * Creates a spec that passes one value.
     *
     * @param name the parameter's name
     * @param type the type's descriptor
     * @param value the value
     * @return the spec
     */
    public static ParamSpec fixed(String name, String type, Object value)
    {
        return new ParamSpec(name, type, ValueMode.FIXED, value, null);
    }

    /**
     * Creates a spec that passes the values fuzzing tries for the type.
     *
     * @param name the parameter's name
     * @param type the type's descriptor
     * @return the spec
     */
    public static ParamSpec fuzz(String name, String type)
    {
        return new ParamSpec(name, type, ValueMode.FUZZ, null, null);
    }

    /**
     * Creates a spec that passes null.
     *
     * @param name the parameter's name
     * @param type the type's descriptor
     * @return the spec
     */
    public static ParamSpec nullValue(String name, String type)
    {
        return new ParamSpec(name, type, ValueMode.NULL, null, null);
    }

    /**
     * Creates a spec that passes a new object.
     *
     * @param name the parameter's name
     * @param type the type's descriptor
     * @param object how the object is made, or null while that is not known
     * @return the spec
     */
    public static ParamSpec object(String name, String type, ObjectSpec object)
    {
        return new ParamSpec(name, type, ValueMode.OBJECT_SPEC, null, object);
    }

    /**
     * Creates the spec a parameter starts with: fuzzed, or zero, false, an empty string or array, and null for other objects.
     *
     * @param name the parameter's name
     * @param type the type's descriptor
     * @param fuzzing true to fuzz the types that can be
     * @return the spec
     */
    public static ParamSpec initial(String name, String type, boolean fuzzing)
    {
        if (fuzzing && canFuzz(type))
        {
            return fuzz(name, type);
        }
        if (type.length() == 1)
        {
            return fixed(name, type, type.equals("Z") ? false : type.equals("C") ? (Object) 'a' : 0);
        }
        if (type.equals("Ljava/lang/String;"))
        {
            return fixed(name, type, "");
        }
        return type.startsWith("[") ? fixed(name, type, new Object[0]) : nullValue(name, type);
    }

    /**
     * Creates the specs the parameters of a method start with.
     *
     * @param descriptor the method's descriptor
     * @param fuzzing true to fuzz the types that can be
     * @return one spec per parameter
     */
    public static List<ParamSpec> initial(String descriptor, boolean fuzzing)
    {
        List<ParamSpec> specs = new ArrayList<>();
        for (String type : DescriptorParser.parameterDescriptors(descriptor))
        {
            specs.add(initial("arg" + specs.size(), type, fuzzing));
        }
        return specs;
    }

    /**
     * Creates the spec for the object an instance method is called on, made by the constructor with the fewest parameters. A constructor itself is called on an object no constructor ran for.
     *
     * @param method the instance method
     * @param fuzzing true to fuzz the parameters of the constructor
     * @return the spec, which does not say yet how the object is made when the class is abstract or has no constructor
     */
    public static ParamSpec receiver(MethodEntry method, boolean fuzzing)
    {
        String typeName = method.getOwnerName();
        return object("this", "L" + typeName + ";", method.getName().equals(CONSTRUCTOR) ? ObjectSpec.withFields(typeName, Map.of()) : construct(method.getClassFile(), fuzzing));
    }

    private static ObjectSpec construct(ClassFile type, boolean fuzzing)
    {
        if ((type.getAccess() & ACC_ABSTRACT) != 0)
        {
            return null;
        }
        MethodEntry fewest = null;
        for (MethodEntry method : type.getMethods())
        {
            if (method.getName().equals(CONSTRUCTOR) && (fewest == null || parameterCount(method) < parameterCount(fewest)))
            {
                fewest = method;
            }
        }
        return fewest == null ? null : ObjectSpec.withConstructor(type.getClassName(), fewest.getDesc(), initial(fewest.getDesc(), fuzzing));
    }

    private static int parameterCount(MethodEntry method)
    {
        return DescriptorParser.parameterDescriptors(method.getDesc()).size();
    }

    /**
     * Tells whether fuzzing has values for a type other than null.
     *
     * @param type the type's descriptor
     * @return true for primitive types and their wrappers, strings, and arrays
     */
    public static boolean canFuzz(String type)
    {
        return type.length() == 1 || type.startsWith("[") || type.equals("Ljava/lang/String;") || TypeNames.unboxed(type) != null;
    }
}
