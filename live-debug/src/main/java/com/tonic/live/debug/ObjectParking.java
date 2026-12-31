package com.tonic.live.debug;

import com.sun.jdi.AbsentInformationException;
import com.sun.jdi.ArrayReference;
import com.sun.jdi.ArrayType;
import com.sun.jdi.ClassNotLoadedException;
import com.sun.jdi.ClassType;
import com.sun.jdi.Field;
import com.sun.jdi.IncompatibleThreadStateException;
import com.sun.jdi.InterfaceType;
import com.sun.jdi.InternalException;
import com.sun.jdi.InvalidTypeException;
import com.sun.jdi.NativeMethodException;
import com.sun.jdi.ObjectReference;
import com.sun.jdi.ReferenceType;
import com.sun.jdi.StackFrame;
import com.sun.jdi.ThreadReference;
import com.sun.jdi.Value;
import com.sun.jdi.VirtualMachine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Hands objects a debugger can find, but an agent cannot, to the agent through a static field of one of its classes. */
public final class ObjectParking
{
    /** The answer when the debugger cannot find the objects and the agent has to look for them itself. */
    public static final int UNAVAILABLE = -1;

    private final VirtualMachine vm;

    ObjectParking(VirtualMachine vm)
    {
        this.vm = vm;
    }

    /**
     * Parks the live instances of a class.
     *
     * @param boxClass the binary name of the class with the field
     * @param boxField the static field that takes the array of objects
     * @param className the binary name of the class
     * @param withSubclasses whether to take instances of its subclasses or implementors too
     * @param most the most objects to park
     * @return the number of objects, or UNAVAILABLE
     */
    public int parkInstances(String boxClass, String boxField, String className, boolean withSubclasses, int most)
    {
        if (!vm.canGetInstanceInfo())
        {
            return UNAVAILABLE;
        }
        return park(boxClass, boxField, objects ->
        {
            Collection<ReferenceType> types = vm.classesByName(className);
            for (ReferenceType type : withSubclasses ? withSubclasses(types) : types)
            {
                if (objects.size() < most)
                {
                    objects.addAll(type.instances(most - objects.size()));
                }
            }
        });
    }

    /**
     * Parks the objects the stacks of all threads refer to.
     *
     * @param boxClass the binary name of the class with the field
     * @param boxField the static field that takes the array of objects
     * @param most the most objects to park
     * @return the number of objects, or UNAVAILABLE
     */
    public int parkStackRoots(String boxClass, String boxField, int most)
    {
        return park(boxClass, boxField, objects ->
        {
            for (ThreadReference thread : vm.allThreads())
            {
                for (StackFrame frame : framesOf(thread))
                {
                    valuesIn(frame).stream().filter(ObjectReference.class::isInstance).limit(most - objects.size()).forEach(value -> objects.add((ObjectReference) value));
                }
            }
        });
    }

    private int park(String boxClass, String boxField, Consumer<List<ObjectReference>> finder)
    {
        vm.suspend();
        try
        {
            List<ObjectReference> objects = new ArrayList<>();
            finder.accept(objects);
            return put(boxClass, boxField, objects);
        }
        catch (InvalidTypeException | ClassNotLoadedException | InternalException e)
        {
            return UNAVAILABLE;
        }
        finally
        {
            vm.resume();
        }
    }

    private int put(String boxClass, String boxField, List<ObjectReference> objects) throws InvalidTypeException, ClassNotLoadedException
    {
        List<ReferenceType> arrays = vm.classesByName("java.lang.Object[]");
        List<ReferenceType> boxes = vm.classesByName(boxClass);
        Field field = boxes.isEmpty() ? null : boxes.get(0).fieldByName(boxField);
        if (arrays.isEmpty() || field == null)
        {
            return UNAVAILABLE;
        }
        ArrayReference array = ((ArrayType) arrays.get(0)).newInstance(objects.size());
        if (!objects.isEmpty())
        {
            array.setValues(objects);
        }
        ((ClassType) boxes.get(0)).setValue(field, array);
        return objects.size();
    }

    private static Collection<ReferenceType> withSubclasses(Collection<ReferenceType> types)
    {
        Set<ReferenceType> all = new LinkedHashSet<>();
        Deque<ReferenceType> open = new ArrayDeque<>(types);
        while (!open.isEmpty())
        {
            ReferenceType type = open.remove();
            if (!all.add(type))
            {
                continue;
            }
            if (type instanceof ClassType)
            {
                open.addAll(((ClassType) type).subclasses());
            }
            else if (type instanceof InterfaceType)
            {
                open.addAll(((InterfaceType) type).implementors());
                open.addAll(((InterfaceType) type).subinterfaces());
            }
        }
        return all;
    }

    private static List<StackFrame> framesOf(ThreadReference thread)
    {
        try
        {
            return thread.frames();
        }
        catch (IncompatibleThreadStateException e)
        {
            return List.of();
        }
    }

    private static List<Value> valuesIn(StackFrame frame)
    {
        List<Value> values = new ArrayList<>();
        values.add(frame.thisObject());
        try
        {
            values.addAll(frame.getArgumentValues());
            values.addAll(frame.getValues(frame.visibleVariables()).values());
        }
        catch (AbsentInformationException | NativeMethodException | InternalException e)
        {
            return values;
        }
        return values;
    }
}
