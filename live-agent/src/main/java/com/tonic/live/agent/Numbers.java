package com.tonic.live.agent;

/** Compares and adds boxed numbers of different types, whole ones without loss and those with a float as floats. */
final class Numbers
{

    private Numbers()
    {
    }

    static boolean equal(Object a, Object b)
    {
        return a.equals(b) || isNumber(a) && isNumber(b) && compare(a, b) == 0;
    }

    static int compare(Object a, Object b)
    {
        if (isWhole(a) && isWhole(b))
        {
            return Long.compare(whole(a), whole(b));
        }
        boolean asFloat = a instanceof Float || b instanceof Float;
        double left = asFloat ? (float) decimal(a) : decimal(a);
        double right = asFloat ? (float) decimal(b) : decimal(b);
        return left == right ? 0 : Double.compare(left, right);
    }

    static Object add(Object a, Object b)
    {
        return isWhole(a) && isWhole(b) ? (Object) (whole(a) + whole(b)) : (Object) (decimal(a) + decimal(b));
    }

    private static boolean isNumber(Object value)
    {
        return value instanceof Number || value instanceof Character;
    }

    private static boolean isWhole(Object value)
    {
        return isNumber(value) && !(value instanceof Float) && !(value instanceof Double);
    }

    private static long whole(Object value)
    {
        return value instanceof Character ? (Character) value : ((Number) value).longValue();
    }

    private static double decimal(Object value)
    {
        return value instanceof Character ? (Character) value : ((Number) value).doubleValue();
    }
}
