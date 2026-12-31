package com.tonic.service.vm;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.DescriptorParser;

import java.util.ArrayList;
import java.util.List;

/** Method lookup shared by the VM execution paths. */
public final class VmSupport
{

    private static final int ACC_STATIC = 0x0008;

    private VmSupport()
    {
    }

    /**
     * Finds a method by name and descriptor.
     *
     * @param classFile the class to search
     * @param methodName the method name
     * @param descriptor the method descriptor, or null or empty to take the first method with that name
     * @return the method, or null if none matches
     */
    public static MethodEntry findMethod(ClassFile classFile, String methodName, String descriptor)
    {
        for (MethodEntry method : classFile.getMethods())
        {
            if (method.getName().equals(methodName)
                    && (descriptor == null || descriptor.isEmpty() || method.getDesc().equals(descriptor)))
            {
                return method;
            }
        }
        return null;
    }

    /**
     * Tells whether a method is static.
     *
     * @param method the method
     * @return false for an instance method
     */
    public static boolean isStatic(MethodEntry method)
    {
        return (method.getAccess() & ACC_STATIC) != 0;
    }

    /**
     * Lists the types of the values a call of a method takes.
     *
     * @param method the method
     * @return the type descriptors in call order, the receiver's first for an instance method
     */
    public static List<String> argumentTypes(MethodEntry method)
    {
        List<String> types = new ArrayList<>(DescriptorParser.parameterDescriptors(method.getDesc()));
        if (!isStatic(method))
        {
            types.add(0, "L" + method.getOwnerName() + ";");
        }
        return types;
    }
}
