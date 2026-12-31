package com.tonic.script.engine;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleBinaryOperator;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** The functions and objects every script of JStudio's own language can use. */
public final class StandardLibrary
{

    private final ScriptContext globals;

    private StandardLibrary(ScriptContext globals)
    {
        this.globals = globals;
    }

    /**
     * Declares the library's names.
     *
     * @param globals the scope to declare them in
     * @param console where the script's messages go
     */
    public static void declareIn(ScriptContext globals, ScriptConsole console)
    {
        StandardLibrary library = new StandardLibrary(globals);
        library.declareMessages(console);
        library.declareTypes();
        library.declare("Array", arrays());
        library.declare("Object", objects());
        library.declare("String", new ScriptObject().function("fromCharCode", code -> (char) code.asInt()));
        library.declare("Math", mathematics());
    }

    private void declare(String name, Object value)
    {
        globals.declare(name, ScriptValue.of(value), true);
    }

    private void declareMessages(ScriptConsole console)
    {
        ScriptFunction log = message(console::info);
        declare("log", log);
        declare("print", log);
        declare("warn", message(console::warn));
        declare("error", message(console::error));
    }

    private static ScriptFunction message(Consumer<String> target)
    {
        return arguments ->
        {
            target.accept(arguments.stream().map(ScriptValue::asString).collect(Collectors.joining(" ")));
            return ScriptValue.NULL;
        };
    }

    private void declareTypes()
    {
        declareFunction("typeof", ScriptValue::typeName);
        declareFunction("parseInt", text -> parseInt(text.asString().trim()));
        declareFunction("parseFloat", ScriptValue::asNumber);
        declareTest("isString", ScriptValue::isString);
        declareTest("isNumber", ScriptValue::isNumber);
        declareTest("isBoolean", ScriptValue::isBoolean);
        declareTest("isNull", ScriptValue::isNull);
        declareTest("isFunction", ScriptValue::isFunction);
        declareTest("isObject", ScriptValue::isObject);
        declareTest("isArray", ScriptValue::isArray);
    }

    private void declareFunction(String name, Function<ScriptValue, ?> work)
    {
        declare(name, ScriptFunction.of(work));
    }

    private void declareTest(String name, Predicate<ScriptValue> test)
    {
        declareFunction(name, test::test);
    }

    private static double parseInt(String text)
    {
        double number = ScriptValue.string(text).asNumber();
        return number < 0 ? Math.ceil(number) : Math.floor(number);
    }

    private static ScriptObject arrays()
    {
        return new ScriptObject().function("isArray", (Function<ScriptValue, ?>) ScriptValue::isArray).variadic("of", elements -> elements);
    }

    private static ScriptObject objects()
    {
        return new ScriptObject()
                .function("keys", object -> List.copyOf(object.asObject().names()))
                .function("values", object -> object.asObject().names().stream().map(object.asObject()::get).collect(Collectors.toList()))
                .function("entries", object -> object.asObject().names().stream().map(name -> List.of(name, object.asObject().get(name))).collect(Collectors.toList()));
    }

    private static ScriptObject mathematics()
    {
        ScriptObject mathematics = new ScriptObject().value("PI", Math.PI).value("E", Math.E).function("random", Math::random);
        declare(mathematics, "abs", Math::abs);
        declare(mathematics, "floor", Math::floor);
        declare(mathematics, "ceil", Math::ceil);
        declare(mathematics, "round", number -> Math.floor(number + 0.5));
        declare(mathematics, "sqrt", Math::sqrt);
        mathematics.function("pow", (base, exponent) -> Math.pow(base.asNumber(), exponent.asNumber()));
        mathematics.variadic("min", numbers -> fold(numbers, Double.POSITIVE_INFINITY, Math::min));
        mathematics.variadic("max", numbers -> fold(numbers, Double.NEGATIVE_INFINITY, Math::max));
        return mathematics;
    }

    private static void declare(ScriptObject mathematics, String name, DoubleUnaryOperator work)
    {
        mathematics.function(name, number -> work.applyAsDouble(number.asNumber()));
    }

    private static double fold(List<ScriptValue> numbers, double start, DoubleBinaryOperator work)
    {
        return numbers.stream().mapToDouble(ScriptValue::asNumber).reduce(start, work);
    }
}
