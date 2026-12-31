package com.tonic.script.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** What scripts can read from and call on an array. */
final class ArrayMembers
{

    private final ScriptValue array;
    private final List<ScriptValue> elements;

    private ArrayMembers(ScriptValue array)
    {
        this.array = array;
        this.elements = array.asArray();
    }

    /**
     * Gives a member of an array.
     *
     * @param array the array
     * @param name the member's name
     * @return the member, or the null value when arrays have none of that name
     */
    static ScriptValue of(ScriptValue array, String name)
    {
        return new ArrayMembers(array).member(name);
    }

    private ScriptValue member(String name)
    {
        switch (name)
        {
            case "length":
                return ScriptValue.number(elements.size());
            case "push":
                return variadic(added -> insert(elements.size(), added));
            case "unshift":
                return variadic(added -> insert(0, added));
            case "pop":
                return function(() -> elements.isEmpty() ? null : elements.remove(elements.size() - 1));
            case "shift":
                return function(() -> elements.isEmpty() ? null : elements.remove(0));
            case "indexOf":
                return function(wanted -> elements.indexOf(wanted));
            case "includes":
                return function(wanted -> elements.contains(wanted));
            case "join":
                return function(separator -> elements.stream().map(ScriptValue::asString).collect(Collectors.joining(separator.isNull() ? "," : separator.asString())));
            case "slice":
                return function(this::slice);
            case "concat":
                return variadic(this::concat);
            case "reverse":
                return function(() -> changed(Collections::reverse));
            case "sort":
                return function(order -> changed(list -> list.sort(order.isNull() ? Comparator.comparing(ScriptValue::asString) : comparing(order.asFunction()))));
            case "forEach":
                return function(work -> forEach(work.asFunction()));
            case "map":
                return function(work -> each(work.asFunction()));
            case "filter":
                return function(test -> matching(test.asFunction()).mapToObj(elements::get).collect(Collectors.toList()));
            case "find":
                return function(test -> matching(test.asFunction()).mapToObj(elements::get).findFirst().orElse(null));
            case "findIndex":
                return function(test -> matching(test.asFunction()).findFirst().orElse(-1));
            case "some":
                return function(test -> matching(test.asFunction()).findAny().isPresent());
            case "every":
                return function(test -> matching(test.asFunction()).count() == elements.size());
            case "reduce":
                return variadic(this::reduce);
            case "flat":
                return function(depth -> flat(elements, depth.isNull() ? 1 : depth.asInt()));
            case "flatMap":
                return function(work -> flat(each(work.asFunction()), 1));
            default:
                return ScriptValue.NULL;
        }
    }

    private int insert(int position, List<ScriptValue> added)
    {
        elements.addAll(position, added);
        return elements.size();
    }

    private List<ScriptValue> slice(ScriptValue start, ScriptValue end)
    {
        int from = position(start, 0);
        return new ArrayList<>(elements.subList(from, Math.max(from, position(end, elements.size()))));
    }

    private int position(ScriptValue value, int fallback)
    {
        int position = value.isNull() ? fallback : value.asInt();
        return Math.min(Math.max(position < 0 ? elements.size() + position : position, 0), elements.size());
    }

    private List<ScriptValue> concat(List<ScriptValue> added)
    {
        List<ScriptValue> all = new ArrayList<>(elements);
        added.forEach(value -> all.addAll(value.isArray() ? value.asArray() : List.of(value)));
        return all;
    }

    private ScriptValue changed(Consumer<List<ScriptValue>> change)
    {
        change.accept(elements);
        return array;
    }

    private static Comparator<ScriptValue> comparing(ScriptFunction order)
    {
        return (left, right) -> (int) Math.signum(order.callWith(left, right).asNumber());
    }

    private ScriptValue call(ScriptFunction work, int index)
    {
        return work.callWith(elements.get(index), index, array);
    }

    private Object forEach(ScriptFunction work)
    {
        for (int index = 0; index < elements.size(); index++)
        {
            call(work, index);
        }
        return null;
    }

    private List<ScriptValue> each(ScriptFunction work)
    {
        return IntStream.range(0, elements.size()).mapToObj(index -> call(work, index)).collect(Collectors.toList());
    }

    private IntStream matching(ScriptFunction test)
    {
        return IntStream.range(0, elements.size()).filter(index -> call(test, index).asBoolean());
    }

    private ScriptValue reduce(List<ScriptValue> arguments)
    {
        ScriptFunction work = arguments.isEmpty() ? null : arguments.get(0).asFunction();
        boolean hasStart = arguments.size() > 1;
        if (work == null || !hasStart && elements.isEmpty())
        {
            throw new ScriptException("reduce needs a function, and a start value when the array is empty");
        }

        ScriptValue result = hasStart ? arguments.get(1) : elements.get(0);
        for (int index = hasStart ? 0 : 1; index < elements.size(); index++)
        {
            result = work.callWith(result, elements.get(index), index, array);
        }
        return result;
    }

    private static List<ScriptValue> flat(List<ScriptValue> elements, int depth)
    {
        List<ScriptValue> all = new ArrayList<>();
        elements.forEach(element -> all.addAll(depth > 0 && element.isArray() ? flat(element.asArray(), depth - 1) : List.of(element)));
        return all;
    }

    private static ScriptValue function(Supplier<?> work)
    {
        return ScriptValue.of(ScriptFunction.of(work));
    }

    private static ScriptValue function(Function<ScriptValue, ?> work)
    {
        return ScriptValue.of(ScriptFunction.of(work));
    }

    private static ScriptValue function(BiFunction<ScriptValue, ScriptValue, ?> work)
    {
        return ScriptValue.of(ScriptFunction.of(work));
    }

    private static ScriptValue variadic(Function<List<ScriptValue>, ?> work)
    {
        return ScriptValue.of(ScriptFunction.ofAll(work));
    }
}
