package com.tonic.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** A run of lines of a source text, counted from 1. */
@Getter
@AllArgsConstructor
public final class LineSpan
{

    /** The first line. */
    private final int startLine;

    /** The last line, which belongs to the span. */
    private final int endLine;

    /**
     * Tells whether a line belongs to the span.
     *
     * @param line the line, counted from 1
     * @return true if it does
     */
    public boolean contains(int line)
    {
        return line >= startLine && line <= endLine;
    }
}
