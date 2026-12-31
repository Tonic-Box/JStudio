package com.tonic.script.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.Getter;

/** A value of a running script. */
public final class ScriptValue
{

    /** The kinds of values. */
    public enum Type
    {
        NULL,
        BOOLEAN,
        NUMBER,
        STRING,
        FUNCTION,
        OBJECT,
        ARRAY,
        NATIVE
    }

    public static final ScriptValue NULL = new ScriptValue(Type.NULL, null);
    public static final ScriptValue TRUE = new ScriptValue(Type.BOOLEAN, true);
    public static final ScriptValue FALSE = new ScriptValue(Type.BOOLEAN, false);

    private static final int TEXT_DEPTH = 3;

    @Getter
    private final Type type;
    private final Object value;

    private ScriptValue(Type type, Object value)
    {
        this.type = type;
        this.value = value;
    }

    /**
     * Turns a Java value into a script value.
     *
     * @param value the value; collections and maps are copied, and what scripts have no type for is kept as it is
     * @return the script value
     */
    public static ScriptValue of(Object value)
    {
        if (value == null)
        {
            return NULL;
        }
        if (value instanceof ScriptValue)
        {
            return (ScriptValue) value;
        }
        if (value instanceof Boolean)
        {
            return bool((Boolean) value);
        }
        if (value instanceof Number)
        {
            return number((Number) value);
        }
        if (value instanceof CharSequence || value instanceof Character)
        {
            return string(value.toString());
        }
        if (value instanceof ScriptFunction)
        {
            return new ScriptValue(Type.FUNCTION, value);
        }
        if (value instanceof ScriptObject)
        {
            return new ScriptValue(Type.OBJECT, value);
        }
        if (value instanceof Collection)
        {
            return new ScriptValue(Type.ARRAY, listOf((Collection<?>) value));
        }
        if (value instanceof Map)
        {
            ScriptObject object = new ScriptObject();
            ((Map<?, ?>) value).forEach((name, member) -> object.value(String.valueOf(name), member));
            return of(object);
        }
        return new ScriptValue(Type.NATIVE, value);
    }

    /**
     * Turns Java values into script values.
     *
     * @param values the values
     * @return a new list that can be changed
     */
    public static List<ScriptValue> listOf(Collection<?> values)
    {
        return values.stream().map(ScriptValue::of).collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Gives a boolean value.
     *
     * @param value the boolean
     * @return the script value
     */
    public static ScriptValue bool(boolean value)
    {
        return value ? TRUE : FALSE;
    }

    /**
     * Gives a number value.
     *
     * @param value the number
     * @return the script value
     */
    public static ScriptValue number(double value)
    {
        return new ScriptValue(Type.NUMBER, value);
    }

    private static ScriptValue number(Number value)
    {
        boolean exact = !(value instanceof Long) || (long) value.doubleValue() == value.longValue();
        return exact ? number(value.doubleValue()) : new ScriptValue(Type.NUMBER, value);
    }

    /**
     * Gives a string value.
     *
     * @param value the string
     * @return the script value
     */
    public static ScriptValue string(String value)
    {
        return new ScriptValue(Type.STRING, value);
    }

    /**
     * Makes an array value over a list.
     *
     * @param elements the elements, which the script can change
     * @return the script value
     */
    public static ScriptValue array(List<ScriptValue> elements)
    {
        return new ScriptValue(Type.ARRAY, elements);
    }

    /** @return whether this is the null value */
    public boolean isNull()
    {
        return type == Type.NULL;
    }

    /** @return whether this is a boolean */
    public boolean isBoolean()
    {
        return type == Type.BOOLEAN;
    }

    /** @return whether this is a number */
    public boolean isNumber()
    {
        return type == Type.NUMBER;
    }

    /** @return whether this is a string */
    public boolean isString()
    {
        return type == Type.STRING;
    }

    /** @return whether this is a function */
    public boolean isFunction()
    {
        return type == Type.FUNCTION;
    }

    /** @return whether this is an object with members */
    public boolean isObject()
    {
        return type == Type.OBJECT;
    }

    /** @return whether this is an array */
    public boolean isArray()
    {
        return type == Type.ARRAY;
    }

    /** @return the value as a condition: null, zero, a number that is none and the empty string are false */
    public boolean asBoolean()
    {
        switch (type)
        {
            case NULL:
                return false;
            case BOOLEAN:
                return (Boolean) value;
            case NUMBER:
                return (Double) value != 0 && !((Double) value).isNaN();
            case STRING:
                return !((String) value).isEmpty();
            default:
                return true;
        }
    }

    /** @return the value as a number, not a number where it is none */
    public double asNumber()
    {
        switch (type)
        {
            case NUMBER:
                return ((Number) value).doubleValue();
            case BOOLEAN:
                return (Boolean) value ? 1 : 0;
            case STRING:
                return parse((String) value);
            default:
                return Double.NaN;
        }
    }

    private static double parse(String text)
    {
        try
        {
            return Double.parseDouble(text);
        }
        catch (NumberFormatException e)
        {
            return Double.NaN;
        }
    }

    /**
     * Gives the value as an int.
     *
     * @return the number without its fraction
     * @throws ScriptException if the value is not a number an int can hold
     */
    public int asInt()
    {
        long number = asLong();
        if (number != (int) number)
        {
            throw new ScriptException("Expected an int, but got " + describe());
        }
        return (int) number;
    }

    /**
     * Gives the value as a long, all its digits included.
     *
     * @return the number without its fraction
     * @throws ScriptException if the value is not a number a long can hold
     */
    public long asLong()
    {
        if (value instanceof Long)
        {
            return (Long) value;
        }
        double number = asNumber();
        if (Double.isNaN(number) || Math.abs(number) > Long.MAX_VALUE)
        {
            throw new ScriptException("Expected a whole number, but got " + describe());
        }
        return (long) number;
    }

    /** @return the number as the smallest of Integer, Long and Double that holds it */
    public Number asExactNumber()
    {
        if (value instanceof Long)
        {
            return (Long) value;
        }
        double number = asNumber();
        if (number == (int) number)
        {
            return (int) number;
        }
        return number == (long) number && Math.abs(number) < Long.MAX_VALUE ? (Number) (long) number : (Number) number;
    }

    /** @return the value as text */
    public String asString()
    {
        return text(0);
    }

    private String text(int depth)
    {
        switch (type)
        {
            case STRING:
                return depth == 0 ? (String) value : "\"" + value + "\"";
            case NUMBER:
                return asExactNumber().toString();
            case FUNCTION:
                return "[function]";
            case ARRAY:
                return depth == TEXT_DEPTH ? "[...]" : asArray().stream().map(element -> element.text(depth + 1)).collect(Collectors.joining(", ", "[", "]"));
            case OBJECT:
                return asObject().getOrigin() != null ? asObject().getOrigin().toString() : depth == TEXT_DEPTH ? "{...}" : members(depth);
            default:
                return String.valueOf(value);
        }
    }

    private String members(int depth)
    {
        ScriptObject object = asObject();
        return object.names().stream().filter(name -> !object.get(name).isFunction()).map(name -> name + ": " + object.get(name).text(depth + 1)).collect(Collectors.joining(", ", "{", "}"));
    }

    /**
     * Gives the function.
     *
     * @return the function
     * @throws ScriptException if the value is not a function
     */
    public ScriptFunction asFunction()
    {
        return (ScriptFunction) require(Type.FUNCTION, "a function");
    }

    /**
     * Gives the object.
     *
     * @return the object itself, so changes to it are seen by the script
     * @throws ScriptException if the value is not an object
     */
    public ScriptObject asObject()
    {
        return (ScriptObject) require(Type.OBJECT, "an object");
    }

    /**
     * Gives the array.
     *
     * @return the list itself, so changes to it are seen by the script
     * @throws ScriptException if the value is not an array
     */
    @SuppressWarnings("unchecked")
    public List<ScriptValue> asArray()
    {
        return (List<ScriptValue>) require(Type.ARRAY, "an array");
    }

    private Object require(Type wanted, String name)
    {
        if (type != wanted)
        {
            throw new ScriptException("Expected " + name + ", but got " + describe());
        }
        return value;
    }

    /**
     * Gives the Java object the value holds or stands for.
     *
     * @param <T> the wanted type
     * @param wanted the wanted type
     * @return the object, or null when the value has none of that type
     */
    public <T> T asJava(Class<T> wanted)
    {
        Object held = type == Type.OBJECT ? asObject().getOrigin() : value;
        return wanted.isInstance(held) ? wanted.cast(held) : null;
    }

    /** @return what the value is, for messages */
    public String describe()
    {
        return type == Type.NULL ? "null" : typeName() + " " + text(1);
    }

    /** @return the name scripts know the value's type by */
    public String typeName()
    {
        return type.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString()
    {
        return asString();
    }

    @Override
    public boolean equals(Object other)
    {
        return other instanceof ScriptValue && type == ((ScriptValue) other).type && Objects.equals(value, ((ScriptValue) other).value);
    }

    @Override
    public int hashCode()
    {
        return Objects.hash(type, value);
    }
}
