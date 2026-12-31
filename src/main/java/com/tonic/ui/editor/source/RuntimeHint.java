package com.tonic.ui.editor.source;

import com.tonic.service.debug.Variable;

import java.awt.Rectangle;

/** The value of a variable of the paused program, written behind the line that gives the variable its value. */
final class RuntimeHint
{
    private static final int LONGEST_TEXT = 24;

    final int line;
    final Variable variable;
    final String text;
    Rectangle bounds;

    RuntimeHint(int line, Variable variable)
    {
        this.line = line;
        this.variable = variable;
        String value = variable.getValue();
        this.text = variable.getName() + " = " + (value.length() > LONGEST_TEXT ? value.substring(0, LONGEST_TEXT) + "..." : value);
    }
}
