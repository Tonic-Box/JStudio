package com.tonic.ui.debug;

import com.tonic.model.CodePlace;
import com.tonic.service.debug.DebugFrame;

import java.util.List;

/** Tells which code the lines of an editor view stand for, so that a breakpoint set in one view shows in the others. Lines are counted from 1. */
public interface CodeLines
{
    /**
     * Finds where a program has to stop to stop at a line.
     *
     * @param line the line
     * @return the first instruction of the line, one for each method that has the line, or none when the line has no code
     */
    List<CodePlace> placesAt(int line);

    /**
     * Finds the line an instruction works for.
     *
     * @param place the instruction
     * @return the line, or -1 when the view does not show the instruction
     */
    int lineOf(CodePlace place);

    /**
     * Finds the line an activation stands at.
     *
     * @param frame the activation
     * @return the line, or -1 when the view does not show the code that runs
     */
    default int lineOf(DebugFrame frame)
    {
        return frame.isOfCurrentCode() ? lineOf(frame.getPlace()) : -1;
    }
}
