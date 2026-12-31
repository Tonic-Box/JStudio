package com.tonic.ui.live.recorder.jfr;

import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

/** A column of a bar table: text, or numbers with a bar behind them. */
final class BarColumn<T>
{

    final String name;
    final Function<T, ?> value;
    /** Writes a number, or null for a column of text. */
    final DoubleFunction<String> format;

    private BarColumn(String name, Function<T, ?> value, DoubleFunction<String> format)
    {
        this.name = name;
        this.value = value;
        this.format = format;
    }

    static <T> BarColumn<T> text(String name, Function<T, String> text)
    {
        return new BarColumn<>(name, text, null);
    }

    static <T> BarColumn<T> number(String name, ToDoubleFunction<T> number, DoubleFunction<String> format)
    {
        return new BarColumn<>(name, number::applyAsDouble, format);
    }
}
