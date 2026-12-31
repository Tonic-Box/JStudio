package com.tonic.live.agent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Looks into the target's classes without running their static initializers. */
final class Reflection
{

    /** Loads the classes that Java makes to call members by reflection. */
    private static final String ACCESSOR_LOADER = "jdk.internal.reflect.DelegatingClassLoader";

    private Reflection()
    {
    }

    /** Lists a class's own static fields. */
    static List<Field> staticFields(Class<?> type)
    {
        return declaredFields(type, true);
    }

    /** Lists the fields its objects have, its own before the inherited ones. */
    static List<Field> instanceFields(Class<?> type)
    {
        List<Field> fields = new ArrayList<>();
        for (Class<?> declaring = type; declaring != null; declaring = declaring.getSuperclass())
        {
            fields.addAll(declaredFields(declaring, false));
        }
        return fields;
    }

    private static List<Field> declaredFields(Class<?> type, boolean ofClass)
    {
        List<Field> fields = new ArrayList<>();
        try
        {
            for (Field field : type.getDeclaredFields())
            {
                if (Modifier.isStatic(field.getModifiers()) == ofClass && field.trySetAccessible())
                {
                    fields.add(field);
                }
            }
        }
        catch (LinkageError e)
        {
            return List.of();
        }
        return fields;
    }

    static boolean isFinal(Field field)
    {
        return Modifier.isFinal(field.getModifiers());
    }

    /** Tells whether reading a class's static fields leaves the program as it is, rather than running the static initializer early. */
    static boolean isInitialized(Class<?> type)
    {
        try
        {
            Class<?> unsafe = Class.forName("jdk.internal.misc.Unsafe");
            Method check = unsafe.getMethod("shouldBeInitialized", Class.class);
            return !(boolean) check.invoke(unsafe.getMethod("getUnsafe").invoke(null), type);
        }
        catch (ReflectiveOperationException e)
        {
            return true;
        }
    }

    /** Tells whether a class comes with Java itself or was made by it to call others by reflection. */
    static boolean isPlatform(Class<?> type)
    {
        return isPlatform(type.getModule(), type.getClassLoader());
    }

    static boolean isPlatform(Module module, ClassLoader loader)
    {
        if (loader != null && loader.getClass().getName().equals(ACCESSOR_LOADER))
        {
            return true;
        }
        return module.isNamed() ? module.getName().startsWith("java.") || module.getName().startsWith("jdk.") : loader == null;
    }
}
