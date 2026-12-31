package com.tonic.ui.core.component;

import lombok.AccessLevel;
import lombok.Getter;

import javax.swing.JLabel;
import java.util.Comparator;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/** A column of a results table: its name, its width, what its cells show and how that is sorted. */
@Getter(AccessLevel.PACKAGE)
public final class ResultsColumn<T>
{

    private final String name;
    private final int width;
    private final Function<T, ?> value;
    private final Comparator<T> order;
    private final BiConsumer<JLabel, T> style;

    private ResultsColumn(String name, int width, Function<T, ?> value, Comparator<T> order, BiConsumer<JLabel, T> style)
    {
        this.name = name;
        this.width = width;
        this.value = value;
        this.order = order;
        this.style = style;
    }

    /**
     * Creates a column of text, sorted without regard to case.
     *
     * @param <T> the type of the results
     * @param name the column header
     * @param width the preferred width
     * @param text what a cell shows for a result
     * @return the column
     */
    public static <T> ResultsColumn<T> text(String name, int width, Function<T, String> text)
    {
        return text(name, width, text, (cell, result) ->
        {
        });
    }

    /**
     * Creates a column of text in its own style, sorted without regard to case.
     *
     * @param <T> the type of the results
     * @param name the column header
     * @param width the preferred width
     * @param text what a cell shows for a result
     * @param style sets the alignment of a cell, and its colors while it is not selected
     * @return the column
     */
    public static <T> ResultsColumn<T> text(String name, int width, Function<T, String> text, BiConsumer<JLabel, T> style)
    {
        return new ResultsColumn<>(name, width, text, Comparator.comparing(text, String.CASE_INSENSITIVE_ORDER), style);
    }

    /**
     * Creates a column of text in its own order and style.
     *
     * @param <T> the type of the results
     * @param name the column header
     * @param width the preferred width
     * @param text what a cell shows for a result
     * @param order how the column sorts the results
     * @param style sets the alignment of a cell, and its colors while it is not selected
     * @return the column
     */
    public static <T> ResultsColumn<T> sorted(String name, int width, Function<T, String> text, Comparator<T> order, BiConsumer<JLabel, T> style)
    {
        return new ResultsColumn<>(name, width, text, order, style);
    }

    /**
     * Creates a column of numbers.
     *
     * @param <T> the type of the results
     * @param name the column header
     * @param width the preferred width
     * @param number what a cell shows for a result
     * @return the column
     */
    public static <T> ResultsColumn<T> number(String name, int width, ToIntFunction<T> number)
    {
        return number(name, width, number, (cell, result) ->
        {
        });
    }

    /**
     * Creates a column of numbers in its own style.
     *
     * @param <T> the type of the results
     * @param name the column header
     * @param width the preferred width
     * @param number what a cell shows for a result
     * @param style sets the alignment of a cell, and its colors while it is not selected
     * @return the column
     */
    public static <T> ResultsColumn<T> number(String name, int width, ToIntFunction<T> number, BiConsumer<JLabel, T> style)
    {
        return new ResultsColumn<>(name, width, number::applyAsInt, Comparator.comparingInt(number), style);
    }
}
