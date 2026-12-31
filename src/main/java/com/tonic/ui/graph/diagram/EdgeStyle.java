package com.tonic.ui.graph.diagram;

import com.mxgraph.util.mxConstants;
import lombok.Getter;

/** The ways the edges of dependence graphs look. */
@Getter
public enum EdgeStyle
{
    CONTROL("#ff6347", true),
    DATA("#4169e1", false),
    FLOW("#32cd32", false);

    /**
     * -- GETTER --
     *  Returns the style as edges are given it.
     *
     * @return the style
     */
    private final String style;

    EdgeStyle(String color, boolean dashed)
    {
        this.style = of(color) + (dashed ? mxConstants.STYLE_DASHED + "=1;" : "");
    }

    /**
     * Makes the style of an edge that is told apart by its color only.
     *
     * @param color the color, as a number sign and six hexadecimal digits
     * @return the style
     */
    public static String of(String color)
    {
        return mxConstants.STYLE_STROKECOLOR + "=" + color + ";";
    }
}
