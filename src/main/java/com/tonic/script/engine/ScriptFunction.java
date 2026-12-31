package com.tonic.script.engine;

import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/** A function a script can call or hand over. */
@FunctionalInterface
public interface ScriptFunction
{

    /**
     * Calls the function.
     *
     * @param arguments the arguments, of which there may be fewer or more than the function uses
     * @return the result, or the null value
     */
    ScriptValue call(List<ScriptValue> arguments);

    /**
     * Calls the function with script or Java values.
     *
     * @param arguments the arguments
     * @return the result, or the null value
     */
    default ScriptValue callWith(Object... arguments)
    {
        return call(ScriptValue.listOf(Arrays.asList(arguments)));
    }

    /**
     * Makes a function without parameters.
     *
     * @param work gives the result, script or Java
     * @return the function
     */
    static ScriptFunction of(Supplier<?> work)
    {
        return arguments -> ScriptValue.of(work.get());
    }

    /**
     * Makes a function with one parameter, which is the null value when it is left out.
     *
     * @param work gives the result, script or Java
     * @return the function
     */
    static ScriptFunction of(Function<ScriptValue, ?> work)
    {
        return arguments -> ScriptValue.of(work.apply(argument(arguments, 0)));
    }

    /**
     * Makes a function with two parameters, which are the null value when they are left out.
     *
     * @param work gives the result, script or Java
     * @return the function
     */
    static ScriptFunction of(BiFunction<ScriptValue, ScriptValue, ?> work)
    {
        return arguments -> ScriptValue.of(work.apply(argument(arguments, 0), argument(arguments, 1)));
    }

    /**
     * Makes a function with any number of parameters.
     *
     * @param work gives the result, script or Java
     * @return the function
     */
    static ScriptFunction ofAll(Function<List<ScriptValue>, ?> work)
    {
        return arguments -> ScriptValue.of(work.apply(arguments));
    }

    private static ScriptValue argument(List<ScriptValue> arguments, int index)
    {
        return index < arguments.size() ? arguments.get(index) : ScriptValue.NULL;
    }
}
