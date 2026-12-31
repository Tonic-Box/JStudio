package com.tonic.live.debug;

import com.sun.jdi.ReferenceType;
import com.sun.jdi.VirtualMachine;

import java.lang.reflect.InaccessibleObjectException;
import java.lang.reflect.Method;

/** What JDI remembers of the classes of a JVM. It only notices code that is replaced through JDI itself. */
final class ClassCache
{
    private static final String CLASS_NAME = "com.sun.tools.jdi.ReferenceTypeImpl";
    private static final Method FORGET = find();

    private ClassCache()
    {
    }

    private static Method find()
    {
        try
        {
            Method method = Class.forName(CLASS_NAME, false, VirtualMachine.class.getClassLoader()).getDeclaredMethod("noticeRedefineClass");
            method.setAccessible(true);
            return method;
        }
        catch (ReflectiveOperationException | InaccessibleObjectException e)
        {
            return null;
        }
    }

    static void forget(VirtualMachine vm)
    {
        if (FORGET == null)
        {
            return;
        }
        for (ReferenceType type : vm.allClasses())
        {
            try
            {
                FORGET.invoke(type);
            }
            catch (ReflectiveOperationException e)
            {
                throw new IllegalStateException("The methods of " + type.name() + " cannot be read again", e);
            }
        }
    }
}
