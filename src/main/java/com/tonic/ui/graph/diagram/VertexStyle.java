package com.tonic.ui.graph.diagram;

import com.tonic.ui.theme.JStudioTheme;

import java.awt.Color;

/** The ways a vertex can look, told apart by the color of its border. */
public enum VertexStyle
{
    NODE,
    ENTRY,
    EXIT,
    CALL,
    PHI,
    HANDLER,
    BLOCK,
    FOCUS,
    EXTERNAL;

    private static final Color GREEN = new Color(0x27ae60);
    private static final Color RED = new Color(0xe74c3c);
    private static final Color PURPLE = new Color(0x9b59b6);
    private static final Color ORANGE = new Color(0xe67e22);

    /**
     * Returns the color that marks such vertices in the current theme.
     *
     * @return the color of the border
     */
    public Color getColor()
    {
        switch (this)
        {
            case ENTRY:
                return GREEN;
            case EXIT:
                return RED;
            case CALL:
                return PURPLE;
            case PHI:
            case HANDLER:
                return ORANGE;
            case BLOCK:
                return JStudioTheme.getInfo();
            case FOCUS:
                return JStudioTheme.getAccent();
            case EXTERNAL:
                return JStudioTheme.getTextSecondary();
            default:
                return JStudioTheme.getBorder();
        }
    }

    Color getFill()
    {
        return this == EXTERNAL ? JStudioTheme.getBgTertiary() : JStudioTheme.getBgSecondary();
    }

    int getBorderWidth()
    {
        switch (this)
        {
            case NODE:
            case EXTERNAL:
                return 1;
            case FOCUS:
                return 3;
            default:
                return 2;
        }
    }
}
