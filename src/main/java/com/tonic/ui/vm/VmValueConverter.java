package com.tonic.ui.vm;

import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.ui.vm.model.HeapReference;
import com.tonic.ui.vm.testgen.objectspec.ObjectFactory.ConstructorCall;
import com.tonic.ui.vm.testgen.objectspec.ObjectFactory.FactoryCall;
import com.tonic.ui.vm.testgen.objectspec.ObjectFactory.FieldInjection;
import com.tonic.util.DescriptorParser;
import java.lang.reflect.Array;
import java.util.List;
import java.util.Map;

/** Converts host values to values of one VM and back, building arrays and the objects described by object specs. */
public final class VmValueConverter
{

    private static final String PRIMITIVES = "ZBCSIJFD";

    private final VmInstance machine;

    VmValueConverter(VmInstance machine)
    {
        this.machine = machine;
    }

    /**
     * Converts host values to VM values, each as its declared type.
     *
     * @param values the host values; may be null
     * @param types the declared type descriptors in the same order
     * @return the VM values, empty for null or empty input
     * @throws IllegalArgumentException if the counts differ or a value cannot be passed as its type
     * @throws IllegalStateException if building an object fails in the VM
     */
    public Object[] toVmAll(Object[] values, List<String> types)
    {
        int count = values == null ? 0 : values.length;
        if (types.size() != count)
        {
            throw new IllegalArgumentException("Expected " + types.size() + " arguments but got " + count);
        }
        Object[] out = new Object[count];
        for (int i = 0; i < count; i++)
        {
            out[i] = toVm(values[i], types.get(i));
        }
        return out;
    }

    /**
     * Converts a host value to a VM value: primitives are narrowed to the declared type, strings and arrays copied into the VM, and constructor, factory and field-injection specs built in it.
     *
     * @param value the host value, or an object of this VM
     * @param type the declared type descriptor
     * @return a boxed primitive, a VM object or null
     * @throws IllegalArgumentException if the value cannot be passed as the type, such as null for a primitive, a boxed number for a reference, or an expression object
     * @throws IllegalStateException if building an object fails in the VM
     */
    public Object toVm(Object value, String type)
    {
        if (isPrimitive(type))
        {
            return narrow(value, type.charAt(0));
        }
        if (value == null || value instanceof ObjectInstance)
        {
            return value;
        }
        if (value instanceof String)
        {
            return machine.getVm().newString((String) value);
        }
        if (value.getClass().isArray())
        {
            return array(value, type);
        }
        if (value instanceof ConstructorCall)
        {
            ConstructorCall call = (ConstructorCall) value;
            return construct(call.getTypeName(), call.getDescriptor(), call.getArgs());
        }
        if (value instanceof FactoryCall)
        {
            FactoryCall call = (FactoryCall) value;
            return callFactory(call.getTypeName(), call.getMethodName(), call.getDescriptor(), call.getArgs());
        }
        if (value instanceof FieldInjection)
        {
            FieldInjection injection = (FieldInjection) value;
            return inject(injection.getTypeName(), injection.getFieldValues());
        }
        throw new IllegalArgumentException("Cannot pass " + value.getClass().getSimpleName() + " " + value + " as " + type);
    }

    /**
     * Converts a VM value to a host value: strings decode, primitive and string arrays copy to host arrays, and other objects become heap references.
     *
     * @param value a boxed primitive, a VM object or null
     * @return the host value, null for a null reference
     */
    public Object toHost(Object value)
    {
        if (!(value instanceof ObjectInstance))
        {
            return value;
        }
        ObjectInstance object = (ObjectInstance) value;
        if (object instanceof ArrayInstance)
        {
            return hostArray((ArrayInstance) object);
        }
        if ("java/lang/String".equals(object.getClassName()))
        {
            return machine.getVm().stringValue(object);
        }
        return new HeapReference(object.getClassName(), object.getIdentityHashCode());
    }

    /**
     * Allocates an object and runs one of its constructors.
     *
     * @param className the class's internal name, with slashes
     * @param descriptor the constructor's descriptor
     * @param args the constructor arguments as host values
     * @return the constructed object
     * @throws IllegalArgumentException if the class or constructor is not found or an argument cannot be passed
     * @throws IllegalStateException if the constructor throws
     */
    public ObjectInstance construct(String className, String descriptor, Object[] args)
    {
        MethodEntry constructor = machine.requireMethod(className, "<init>", descriptor);
        Object[] params = toVmAll(args, DescriptorParser.parameterDescriptors(descriptor));
        ObjectInstance object = machine.getVm().newObject(className);
        run(constructor, withReceiver(object, params));
        return object;
    }

    /**
     * Puts a receiver before the arguments of a call.
     *
     * @param receiver the instance the method is called on
     * @param params the arguments
     * @return the values in call order
     */
    public static Object[] withReceiver(Object receiver, Object[] params)
    {
        Object[] all = new Object[params.length + 1];
        all[0] = receiver;
        System.arraycopy(params, 0, all, 1, params.length);
        return all;
    }

    /**
     * Converts a boxed value to a primitive type.
     *
     * @param value a Number, Character or Boolean
     * @param type the primitive's descriptor character
     * @return the value boxed as that type
     * @throws IllegalArgumentException if the value is null or no primitive
     */
    public static Object narrow(Object value, char type)
    {
        Number number;
        if (value instanceof Boolean)
        {
            number = (Boolean) value ? 1 : 0;
        }
        else if (value instanceof Character)
        {
            number = (int) (Character) value;
        }
        else if (value instanceof Number)
        {
            number = (Number) value;
        }
        else
        {
            throw new IllegalArgumentException("Cannot pass " + (value == null ? "null" : value.getClass().getSimpleName() + " " + value) + " as primitive " + type);
        }
        switch (type)
        {
            case 'Z':
                return number.longValue() != 0;
            case 'B':
                return (byte) number.longValue();
            case 'C':
                return (char) number.longValue();
            case 'S':
                return (short) number.longValue();
            case 'J':
                return number.longValue();
            case 'F':
                return number.floatValue();
            case 'D':
                return number.doubleValue();
            default:
                return (int) number.longValue();
        }
    }

    private Object callFactory(String className, String methodName, String descriptor, Object[] args)
    {
        MethodEntry factory = machine.requireMethod(className, methodName, descriptor);
        if (!VmSupport.isStatic(factory))
        {
            throw new IllegalArgumentException("Factory method is not static: " + className + "." + methodName + descriptor);
        }
        if (isPrimitive(DescriptorParser.returnDescriptor(descriptor)) || descriptor.endsWith(")V"))
        {
            throw new IllegalStateException("Factory method " + className + "." + methodName + descriptor + " does not return an object");
        }
        return run(factory, toVmAll(args, DescriptorParser.parameterDescriptors(descriptor)));
    }

    private ObjectInstance inject(String className, Map<String, Object> fieldValues)
    {
        ObjectInstance object = machine.getVm().newObject(className);
        for (Map.Entry<String, Object> entry : fieldValues.entrySet())
        {
            FieldEntry field = findField(className, entry.getKey());
            object.setField(field.getOwnerName(), field.getName(), field.getDesc(), toVm(entry.getValue(), field.getDesc()));
        }
        return object;
    }

    private FieldEntry findField(String className, String fieldName)
    {
        ClassFile classFile = machine.getClassPool().get(className);
        while (classFile != null)
        {
            for (FieldEntry field : classFile.getFields())
            {
                if (field.getName().equals(fieldName) && (field.getAccess() & 0x0008) == 0)
                {
                    return field;
                }
            }
            String superName = classFile.getSuperClassName();
            classFile = superName == null ? null : machine.getClassPool().get(superName);
        }
        throw new IllegalArgumentException("Instance field not found: " + className + "." + fieldName);
    }

    private Object run(MethodEntry method, Object[] args)
    {
        VmRun run = machine.execute(method, null, args);
        if (!run.isSuccess())
        {
            throw new IllegalStateException(method.getOwnerName() + "." + method.getName() + method.getDesc() + " failed: " + run.getFailure());
        }
        return run.getReturnValue();
    }

    private ArrayInstance array(Object hostArray, String type)
    {
        String component = type.startsWith("[") ? type.substring(1) : descriptorOf(hostArray.getClass().getComponentType());
        int length = Array.getLength(hostArray);
        ArrayInstance array = machine.getVm().newArray(component, length);
        for (int i = 0; i < length; i++)
        {
            array.set(i, toVm(Array.get(hostArray, i), component));
        }
        return array;
    }

    private Object hostArray(ArrayInstance array)
    {
        Object host = Array.newInstance(hostClassOf(array.getComponentType()), array.getLength());
        for (int i = 0; i < array.getLength(); i++)
        {
            Array.set(host, i, toHost(array.get(i)));
        }
        return host;
    }

    private static Class<?> hostClassOf(String descriptor)
    {
        switch (descriptor)
        {
            case "Z":
                return boolean.class;
            case "B":
                return byte.class;
            case "C":
                return char.class;
            case "S":
                return short.class;
            case "I":
                return int.class;
            case "J":
                return long.class;
            case "F":
                return float.class;
            case "D":
                return double.class;
            case "Ljava/lang/String;":
                return String.class;
            default:
                return Object.class;
        }
    }

    private static String descriptorOf(Class<?> type)
    {
        if (type.isPrimitive())
        {
            return String.valueOf(PRIMITIVES.charAt(List.of(boolean.class, byte.class, char.class, short.class, int.class, long.class, float.class, double.class).indexOf(type)));
        }
        if (type.isArray())
        {
            return type.getName().replace('.', '/');
        }
        return "L" + type.getName().replace('.', '/') + ";";
    }

    private static boolean isPrimitive(String type)
    {
        return type.length() == 1 && PRIMITIVES.indexOf(type.charAt(0)) >= 0;
    }
}
