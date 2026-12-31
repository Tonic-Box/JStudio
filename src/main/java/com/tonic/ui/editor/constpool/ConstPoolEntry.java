package com.tonic.ui.editor.constpool;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Locale;

/** One constant: its number, the name of its type, what is shown of it, and how the class file spells that. */
@Getter
@AllArgsConstructor(access = AccessLevel.PACKAGE)
final class ConstPoolEntry
{
    private final int index;
    private final String type;
    private final String value;
    private final String rawValue;

    ConstPoolEntry(int index, String type, String value)
    {
        this(index, type, value, value);
    }

    boolean contains(String lowerCaseText)
    {
        return value.toLowerCase(Locale.ROOT).contains(lowerCaseText) || rawValue.toLowerCase(Locale.ROOT).contains(lowerCaseText) || String.valueOf(index).contains(lowerCaseText);
    }
}
