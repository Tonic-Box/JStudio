package com.tonic.cli.output;

import java.util.Arrays;
import java.util.stream.Collectors;

/** Writes rows of comma-separated values. */
final class CsvText
{

    private CsvText()
    {
    }

    static String row(Object... values)
    {
        return Arrays.stream(values).map(CsvText::cell).collect(Collectors.joining(",", "", "\n"));
    }

    private static String cell(Object value)
    {
        String text = value == null ? "" : value.toString();
        boolean needsQuotes = text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r");
        return needsQuotes ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
    }
}
