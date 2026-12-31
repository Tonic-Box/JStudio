package com.tonic.live.debug;

import com.sun.jdi.LocalVariable;
import com.sun.jdi.Location;
import com.sun.jdi.Method;
import com.sun.jdi.VirtualMachine;

import java.lang.reflect.Constructor;
import java.lang.reflect.InaccessibleObjectException;

/** Local variables given by slot and type. JDI only knows the variables a class records, and stripped classes record none, although the JVM reads any slot. */
final class SlotVariables
{
    private static final String CLASS_NAME = "com.sun.tools.jdi.LocalVariableImpl";
    private static final Constructor<?> CONSTRUCTOR = find();

    private SlotVariables()
    {
    }

    private static Constructor<?> find()
    {
        try
        {
            Constructor<?> constructor = Class.forName(CLASS_NAME, false, VirtualMachine.class.getClassLoader()).getDeclaredConstructor(VirtualMachine.class, Method.class, int.class, Location.class, Location.class, String.class, String.class, String.class);
            constructor.setAccessible(true);
            return constructor;
        }
        catch (ReflectiveOperationException | InaccessibleObjectException e)
        {
            return null;
        }
    }

    /** Describes a variable that is only looked at where the activation stands, which is all the range it needs. */
    static LocalVariable of(Location at, int slot, String descriptor)
    {
        if (CONSTRUCTOR == null)
        {
            throw new IllegalStateException("Java does not let JStudio read variables of another JVM. Start JStudio with java -jar, or with --add-opens jdk.jdi/com.sun.tools.jdi=ALL-UNNAMED.");
        }
        try
        {
            return (LocalVariable) CONSTRUCTOR.newInstance(at.virtualMachine(), at.method(), slot, at, at, "slot" + slot, descriptor, null);
        }
        catch (ReflectiveOperationException e)
        {
            throw new IllegalStateException("The variable in slot " + slot + " of " + at.method() + " cannot be described", e);
        }
    }
}
