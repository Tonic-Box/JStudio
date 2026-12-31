package com.tonic.live.value;

import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Map;

/** Conversions between type descriptors, classes and the names people read. */
public final class TypeNames
{

    private static final Map<Character, String> PRIMITIVES = Map.of('B', "byte", 'C', "char", 'D', "double", 'F', "float", 'I', "int", 'J', "long", 'S', "short", 'Z', "boolean", 'V', "void");
    private static final Map<String, String> UNBOXED = Map.of("Ljava/lang/Boolean;", "Z", "Ljava/lang/Byte;", "B", "Ljava/lang/Character;", "C", "Ljava/lang/Short;", "S", "Ljava/lang/Integer;", "I", "Ljava/lang/Long;", "J", "Ljava/lang/Float;", "F", "Ljava/lang/Double;", "D");

    private TypeNames()
    {
    }

    /**
     * Names a type as in source code, without its package.
     *
     * @param descriptor the type's descriptor
     * @return the name, such as String[], or the descriptor itself when it is malformed
     */
    public static String simple(String descriptor)
    {
        int dimensions = descriptor.lastIndexOf('[') + 1;
        String element = descriptor.substring(dimensions);
        String name = element.length() == 1 ? PRIMITIVES.get(element.charAt(0)) : null;
        if (element.startsWith("L") && element.endsWith(";"))
        {
            name = element.substring(Math.max(element.lastIndexOf('/'), 0) + 1, element.length() - 1);
        }
        return name == null ? descriptor : name + "[]".repeat(dimensions);
    }

    /**
     * Tells what a class such as java/lang/Integer wraps.
     *
     * @param descriptor the type's descriptor
     * @return the descriptor of the primitive type, or null when it is not one of those classes
     */
    public static String unboxed(String descriptor)
    {
        return UNBOXED.get(descriptor);
    }

    /**
     * Names the class that wraps a primitive type.
     *
     * @param primitive the primitive type's descriptor
     * @return the internal name, such as java/lang/Integer
     */
    public static String wrapperOf(String primitive)
    {
        return UNBOXED.entrySet().stream().filter(entry -> entry.getValue().equals(primitive)).map(entry -> entry.getKey().substring(1, entry.getKey().length() - 1)).findFirst().orElseThrow();
    }

    /**
     * Gives the internal name of a class without the number that the JVM adds to the classes of lambdas and other hidden ones.
     *
     * @param className the name as Class.getName and stack traces give it, such as a.B$$Lambda$14/0x0800
     * @return the internal name, such as a/B$$Lambda$14
     */
    public static String internal(String className)
    {
        int number = className.indexOf('/');
        return (number < 0 ? className : className.substring(0, number)).replace('.', '/');
    }

    /**
     * Describes a class.
     *
     * @param type the class
     * @return its descriptor
     */
    public static String descriptorOf(Class<?> type)
    {
        return MethodType.methodType(type).toMethodDescriptorString().substring(2);
    }

    /**
     * Describes a method.
     *
     * @param method the method
     * @return its descriptor
     */
    public static String descriptorOf(Method method)
    {
        return MethodType.methodType(method.getReturnType(), method.getParameterTypes()).toMethodDescriptorString();
    }
}
