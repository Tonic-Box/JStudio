package com.tonic.ui.graph.diagram;

import com.mxgraph.model.mxIGraphModel;
import com.mxgraph.view.mxGraph;
import com.mxgraph.view.mxStylesheet;

/** A graph that can be looked at and not changed. Its vertices draw their own labels, see the canvas. */
public final class ReadOnlyGraph extends mxGraph
{

    /** Creates an empty graph. */
    public ReadOnlyGraph()
    {
        this(null, null);
    }

    ReadOnlyGraph(mxIGraphModel model, mxStylesheet stylesheet)
    {
        super(model, stylesheet);
        setHtmlLabels(false);
        setAllowDanglingEdges(false);
        setCellsEditable(false);
        setCellsResizable(false);
        setCellsMovable(false);
        setCellsBendable(false);
        setCellsDisconnectable(false);
        setEdgeLabelsMovable(false);
        setVertexLabelsMovable(false);
    }

    @Override
    public String getLabel(Object cell)
    {
        return getModel().getValue(cell) instanceof GraphVertex ? "" : super.getLabel(cell);
    }

    @Override
    public String getToolTipForCell(Object cell)
    {
        Object value = getModel().getValue(cell);
        return value instanceof GraphVertex ? ((GraphVertex) value).getLabel().toHtml() : super.getToolTipForCell(cell);
    }
}
