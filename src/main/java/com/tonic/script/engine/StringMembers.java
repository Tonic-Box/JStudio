package com.tonic.script.engine;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** What scripts can read from and call on a string. */
final class StringMembers
{

    private StringMembers()
    {
    }

    /**
     * Gives a member of a string.
     *
     * @param text the string
     * @param name the member's name
     * @return the member, or the null value when strings have none of that name
     */
    static ScriptValue of(String text, String name)
    {
        switch (name)
        {
            case "length":
                return ScriptValue.number(text.length());
            case "toLowerCase":
                return function(() -> text.toLowerCase(Locale.ROOT));
            case "toUpperCase":
                return function(() -> text.toUpperCase(Locale.ROOT));
            case "trim":
                return function(text::trim);
            case "startsWith":
                return function(argument -> text.startsWith(argument.asString()));
            case "endsWith":
                return function(argument -> text.endsWith(argument.asString()));
            case "includes":
            case "contains":
                return function(argument -> text.contains(argument.asString()));
            case "indexOf":
                return function(argument -> text.indexOf(argument.asString()));
            case "lastIndexOf":
                return function(argument -> text.lastIndexOf(argument.asString()));
            case "charAt":
                return function(argument -> text.charAt(argument.asInt()));
            case "charCodeAt":
                return function(argument -> (int) text.charAt(argument.asInt()));
            case "substring":
                return function((start, end) -> substring(text, start, end));
            case "replace":
            case "replaceAll":
                return function((searched, replacement) -> text.replace(searched.asString(), replacement.asString()));
            case "split":
                return function(separator -> split(text, separator.asString()));
            default:
                return ScriptValue.NULL;
        }
    }

    private static String substring(String text, ScriptValue start, ScriptValue end)
    {
        int from = Math.min(Math.max(start.asInt(), 0), text.length());
        int to = end.isNull() ? text.length() : Math.min(Math.max(end.asInt(), 0), text.length());
        return text.substring(Math.min(from, to), Math.max(from, to));
    }

    private static List<String> split(String text, String separator)
    {
        return Arrays.asList(separator.isEmpty() ? text.split("") : text.split(Pattern.quote(separator), -1));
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
}
