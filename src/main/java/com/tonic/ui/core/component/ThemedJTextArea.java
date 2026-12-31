package com.tonic.ui.core.component;

import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JTextArea;

/** A text area in the code font. */
public class ThemedJTextArea extends JTextArea
{

    /** Creates an empty text area. */
    public ThemedJTextArea()
    {
        this(0, 0);
    }

    /**
     * Creates an empty text area.
     *
     * @param rows the number of rows it asks room for
     * @param columns the number of columns it asks room for
     */
    public ThemedJTextArea(int rows, int columns)
    {
        super(rows, columns);
        setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_NORMAL));
    }
}
