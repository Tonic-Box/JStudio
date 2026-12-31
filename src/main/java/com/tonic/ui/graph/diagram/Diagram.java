package com.tonic.ui.graph.diagram;

import com.mxgraph.util.mxConstants;
import com.mxgraph.view.mxGraph;
import com.mxgraph.view.mxStylesheet;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Html;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** A graph while it is drawn, off the event thread: first the vertices are added, then the edges, then it is laid out. */
public final class Diagram
{

    /** The most vertices that are drawn. */
    public static final int MAX_VERTICES = 5_000;

    private final mxGraph graph = new ReadOnlyGraph();
    private final Map<Object, Object> cells = new HashMap<>();
    private final BooleanSupplier cancelled;
    private int vertexCount;

    /**
     * Starts an empty diagram in the colors of the current theme.
     *
     * @param scale the size it is shown at first, 1 being the actual size
     * @param cancelled tells whether it is no longer wanted
     */
    public Diagram(double scale, BooleanSupplier cancelled)
    {
        this.cancelled = cancelled;
        graph.getView().setScale(scale);
        addStyles(graph.getStylesheet());
        graph.getModel().beginUpdate();
    }

    private static void addStyles(mxStylesheet stylesheet)
    {
        for (VertexStyle style : VertexStyle.values())
        {
            Map<String, Object> vertex = new HashMap<>();
            vertex.put(mxConstants.STYLE_SHAPE, mxConstants.SHAPE_RECTANGLE);
            vertex.put(mxConstants.STYLE_ROUNDED, true);
            vertex.put(mxConstants.STYLE_ARCSIZE, 8);
            vertex.put(mxConstants.STYLE_FILLCOLOR, Html.color(style.getFill()));
            vertex.put(mxConstants.STYLE_STROKECOLOR, Html.color(style.getColor()));
            vertex.put(mxConstants.STYLE_STROKEWIDTH, style.getBorderWidth());
            stylesheet.putCellStyle(style.name(), vertex);
        }

        Map<String, Object> edge = stylesheet.getDefaultEdgeStyle();
        edge.put(mxConstants.STYLE_ROUNDED, true);
        edge.put(mxConstants.STYLE_STROKEWIDTH, 1.5);
        edge.put(mxConstants.STYLE_ENDARROW, mxConstants.ARROW_CLASSIC);
        edge.put(mxConstants.STYLE_FONTCOLOR, Html.color(JStudioTheme.getTextSecondary()));
        edge.put(mxConstants.STYLE_FONTSIZE, 9);
    }

    /**
     * Adds vertices. Those past the most that are drawn are only counted.
     *
     * @param <T> the type of the nodes
     * @param nodes what the vertices stand for
     * @param renderer decides how they are shown
     */
    public <T> void addVertices(Collection<? extends T> nodes, GraphVertexRenderer<T> renderer)
    {
        vertexCount += nodes.size();
        if (isTooLarge())
        {
            return;
        }
        for (T node : nodes)
        {
            GraphLabel label = renderer.label(node);
            cells.put(node, graph.insertVertex(graph.getDefaultParent(), null, new GraphVertex(node, label), 0, 0, label.getWidth(), label.getHeight(), renderer.style(node).name()));
        }
    }

    /**
     * Adds an edge, unless one of its ends was not added.
     *
     * @param source the node it starts at
     * @param target the node it ends at
     * @param label what is written on it, or empty
     * @param style its style
     */
    public void addEdge(Object source, Object target, String label, String style)
    {
        Object from = cells.get(source);
        Object to = cells.get(target);
        if (from != null && to != null && !isTooLarge())
        {
            graph.insertEdge(graph.getDefaultParent(), null, label, from, to, style);
        }
    }

    /** Throws a cancellation exception once the diagram is no longer wanted; to be called now and then while its contents are made. */
    public void stopIfCancelled()
    {
        if (cancelled.getAsBoolean())
        {
            throw new CancellationException("diagram");
        }
    }

    /**
     * Returns how many vertices were added.
     *
     * @return the number, with those that are not drawn
     */
    public int getVertexCount()
    {
        return vertexCount;
    }

    /**
     * Tells whether there are more vertices than are drawn.
     *
     * @return true if nothing is drawn for that reason
     */
    public boolean isTooLarge()
    {
        return vertexCount > MAX_VERTICES;
    }

    /**
     * Arranges the vertices and finishes the diagram.
     *
     * @param layout the way to arrange them
     * @return the graph, empty when it is too large
     */
    public mxGraph finish(GraphLayout layout)
    {
        if (isTooLarge())
        {
            return new ReadOnlyGraph();
        }
        layout.arrange(graph, cancelled);
        graph.getModel().endUpdate();
        return graph;
    }
}
