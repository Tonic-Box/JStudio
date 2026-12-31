package com.tonic.live.agent;

import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import java.lang.reflect.Array;
import java.util.Set;

/** Conversions between the target's values and the text users read and type. */
final class Values
{

    private static final int LONGEST_LABEL = 200;
    private static final int LONGEST_VALUE = 100_000;
    private static final Set<Class<?>> VALUE_TYPES = Set.of(String.class, Boolean.class, Byte.class, Character.class, Short.class, Integer.class, Long.class, Float.class, Double.class);

    private Values()
    {
    }

    /** Tells a string or boxed primitive from an object that has parts to look into. */
    static boolean isValue(Object object)
    {
        return VALUE_TYPES.contains(object.getClass());
    }

    /** Tells whether what describe gives for a field can be changed and read back by parse. */
    static boolean canEdit(Class<?> type, Object value)
    {
        return !type.isArray() && ValueParser.canType(TypeNames.descriptorOf(type)) && (value == null || isValue(value)) && !isTooLong(value);
    }

    private static boolean isTooLong(Object value)
    {
        return value instanceof String && ((String) value).length() > LONGEST_VALUE;
    }

    static String describe(Object value)
    {
        return describe(value, isTooLong(value) ? LONGEST_VALUE : Integer.MAX_VALUE);
    }

    /** Names an object, or gives the beginning of a value. */
    static String label(Object object)
    {
        return describe(object, LONGEST_LABEL);
    }

    private static String describe(Object value, int longest)
    {
        if (value instanceof String || value instanceof Character)
        {
            return ValueParser.describe(value, longest);
        }
        if (value == null || isValue(value))
        {
            return String.valueOf(value);
        }
        if (value instanceof Enum)
        {
            return ((Enum<?>) value).getDeclaringClass().getName() + "." + ((Enum<?>) value).name();
        }
        Class<?> type = value.getClass();
        String name = type.isArray() ? type.getComponentType().getTypeName() + "[" + Array.getLength(value) + "]" : type.getName();
        return name + "@" + Integer.toHexString(System.identityHashCode(value));
    }

    static Object parse(String text, Class<?> type) throws ValueParseException
    {
        Object value = ValueParser.parse(text, TypeNames.descriptorOf(type));
        return type.isArray() && value != null ? toArray((Object[]) value, type.getComponentType()) : value;
    }

    private static Object toArray(Object[] elements, Class<?> type)
    {
        Object array = Array.newInstance(type, elements.length);
        for (int i = 0; i < elements.length; i++)
        {
            Object element = elements[i];
            Array.set(array, i, type.isArray() && element != null ? toArray((Object[]) element, type.getComponentType()) : element);
        }
        return array;
    }
}
