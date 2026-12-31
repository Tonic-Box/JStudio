package com.tonic.service.vm.arguments;

import com.tonic.util.DescriptorParser;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;

/** How an object that is passed to a method is made: by a constructor, by a static method, from its field values or from a template. */
@Getter
public final class ObjectSpec
{

    private final String typeName;
    private final ConstructionMode mode;
    private final String methodName;
    private final String methodDescriptor;
    private final List<ParamSpec> arguments;
    private final Map<String, ParamSpec> fields;
    private final String templateName;

    private ObjectSpec(String typeName, ConstructionMode mode, String methodName, String methodDescriptor, List<ParamSpec> arguments, Map<String, ParamSpec> fields, String templateName)
    {
        this.typeName = typeName;
        this.mode = mode;
        this.methodName = methodName;
        this.methodDescriptor = methodDescriptor;
        this.arguments = List.copyOf(arguments);
        this.fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
        this.templateName = templateName;
    }

    /**
     * Creates a spec that calls a constructor.
     *
     * @param typeName the class's internal name, with slashes
     * @param descriptor the constructor's descriptor
     * @param arguments what is passed to it
     * @return the spec
     */
    public static ObjectSpec withConstructor(String typeName, String descriptor, List<ParamSpec> arguments)
    {
        return new ObjectSpec(typeName, ConstructionMode.CONSTRUCTOR, "<init>", descriptor, arguments, Map.of(), null);
    }

    /**
     * Creates a spec that calls a static method of the class.
     *
     * @param typeName the class's internal name, with slashes
     * @param methodName the method's name
     * @param descriptor the method's descriptor
     * @param arguments what is passed to it
     * @return the spec
     */
    public static ObjectSpec withFactory(String typeName, String methodName, String descriptor, List<ParamSpec> arguments)
    {
        return new ObjectSpec(typeName, ConstructionMode.FACTORY_METHOD, methodName, descriptor, arguments, Map.of(), null);
    }

    /**
     * Creates a spec that sets fields of an object no constructor ran for.
     *
     * @param typeName the class's internal name, with slashes
     * @param fields what each field is set to, by name; others keep zero, false or null
     * @return the spec
     */
    public static ObjectSpec withFields(String typeName, Map<String, ParamSpec> fields)
    {
        return new ObjectSpec(typeName, ConstructionMode.FIELD_INJECTION, null, null, List.of(), fields, null);
    }

    /**
     * Creates a spec that makes the object as a saved template says.
     *
     * @param typeName the class's internal name, with slashes
     * @param templateName the template's name
     * @return the spec
     */
    public static ObjectSpec fromTemplate(String typeName, String templateName)
    {
        return new ObjectSpec(typeName, ConstructionMode.TEMPLATE, null, null, List.of(), Map.of(), templateName);
    }

    /**
     * Creates a spec for null.
     *
     * @param typeName the class's internal name, with slashes
     * @return the spec
     */
    public static ObjectSpec nullSpec(String typeName)
    {
        return new ObjectSpec(typeName, ConstructionMode.NULL, null, null, List.of(), Map.of(), null);
    }

    /**
     * Describes the spec in a few words.
     *
     * @return the call with the types of its parameters, the fields that are set, the template or null
     */
    public String getSummary()
    {
        String type = DescriptorParser.extractSimpleName(typeName);
        switch (mode)
        {
            case CONSTRUCTOR:
                return "new " + type + "(" + DescriptorParser.formatMethodParams(methodDescriptor) + ")";
            case FACTORY_METHOD:
                return type + "." + methodName + "(" + DescriptorParser.formatMethodParams(methodDescriptor) + ")";
            case FIELD_INJECTION:
                return type + " with " + (fields.isEmpty() ? "no fields set" : String.join(", ", fields.keySet()));
            case TEMPLATE:
                return "template " + templateName;
            default:
                return "null";
        }
    }
}
