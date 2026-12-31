package com.tonic.ui.graph.diagram;

import com.mxgraph.model.mxICell;
import com.mxgraph.swing.view.mxInteractiveCanvas;
import com.mxgraph.util.mxConstants;
import com.mxgraph.util.mxUtils;
import com.mxgraph.view.mxCellState;
import java.awt.BasicStroke;
import java.awt.RenderingHints;
import java.awt.Stroke;
import java.util.HashMap;
import java.util.Map;

/** Draws the vertices of a graph with their own labels. */
final class LabelCanvas extends mxInteractiveCanvas
{

    private static final double SMALLEST_DASHED = 0.5;
    private static final double SMALLEST_SMOOTH = 0.1;
    private static final Stroke THINNEST = new BasicStroke(0);

    @Override
    public Object drawCell(mxCellState state)
    {
        if (scale < SMALLEST_SMOOTH)
        {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
        }
        Object shape = super.drawCell(state);
        Object value = ((mxICell) state.getCell()).getValue();
        if (value instanceof GraphVertex)
        {
            ((GraphVertex) value).getLabel().paint(g, translate.x + state.getX(), translate.y + state.getY(), scale);
        }
        return shape;
    }

    /** Makes simpler lines for a small graph; dashes too small to be seen would take minutes to draw on a long edge. */
    @Override
    public Stroke createStroke(Map<String, Object> style)
    {
        if (scale < SMALLEST_SMOOTH)
        {
            return THINNEST;
        }
        if (scale >= SMALLEST_DASHED || !mxUtils.isTrue(style, mxConstants.STYLE_DASHED))
        {
            return super.createStroke(style);
        }
        Map<String, Object> solid = new HashMap<>(style);
        solid.remove(mxConstants.STYLE_DASHED);
        return super.createStroke(solid);
    }
}
