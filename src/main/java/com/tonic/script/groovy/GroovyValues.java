package com.tonic.script.groovy;

import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import groovy.lang.Closure;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Turns the values JStudio's script helpers work with into Groovy ones and back. */
final class GroovyValues
{

    private GroovyValues()
    {
    }

    /** A helper's function as Groovy calls it. */
    private static final class FunctionClosure extends Closure<Object>
    {

        private final transient ScriptFunction function;

        private FunctionClosure(ScriptFunction function)
        {
            super(null);
            this.function = function;
        }

        /**
         * Calls the function.
         *
         * @param arguments the arguments
         * @return its result
         */
        public Object doCall(Object... arguments)
        {
            return toGroovy(function.call(toScript(arguments)));
        }
    }

    /**
     * Gives a helper's value to Groovy.
     *
     * @param value the value
     * @return the Groovy value
     */
    static Object toGroovy(ScriptValue value)
    {
        switch (value.getType())
        {
            case NULL:
                return null;
            case BOOLEAN:
                return value.asBoolean();
            case NUMBER:
                return value.asExactNumber();
            case STRING:
                return value.asString();
            case FUNCTION:
                return new FunctionClosure(value.asFunction());
            case ARRAY:
                return value.asArray().stream().map(GroovyValues::toGroovy).collect(Collectors.toList());
            case OBJECT:
                return new GroovyObjectView(value.asObject());
            default:
                return value.asJava(Object.class);
        }
    }

    /**
     * Gives Groovy arguments to a helper.
     *
     * @param arguments the arguments
     * @return the script values
     */
    static List<ScriptValue> toScript(Object[] arguments)
    {
        return Arrays.stream(arguments).map(GroovyValues::toScript).collect(Collectors.toList());
    }

    /**
     * Gives a Groovy value to a helper.
     *
     * @param value the value
     * @return the script value
     */
    static ScriptValue toScript(Object value)
    {
        if (value instanceof GroovyObjectView)
        {
            return ScriptValue.of(((GroovyObjectView) value).getObject());
        }
        if (value instanceof FunctionClosure)
        {
            return ScriptValue.of(((FunctionClosure) value).function);
        }
        if (value instanceof Closure)
        {
            return ScriptValue.of(functionOf((Closure<?>) value));
        }
        if (value instanceof Collection)
        {
            return ScriptValue.array(toScript(((Collection<?>) value).toArray()));
        }
        if (value instanceof Object[])
        {
            return ScriptValue.array(toScript((Object[]) value));
        }
        if (value instanceof Map)
        {
            ScriptObject object = new ScriptObject();
            ((Map<?, ?>) value).forEach((name, member) -> object.value(String.valueOf(name), toScript(member)));
            return ScriptValue.of(object);
        }
        return ScriptValue.of(value);
    }

    private static ScriptFunction functionOf(Closure<?> closure)
    {
        int wanted = closure.getMaximumNumberOfParameters();
        return arguments -> toScript(closure.call(IntStream.range(0, wanted).mapToObj(index -> index < arguments.size() ? toGroovy(arguments.get(index)) : null).toArray()));
    }
}
