package com.tonic.ui.graph.diagram;

/** Decides how the nodes of a graph are shown. */
public interface GraphVertexRenderer<T>
{

    /**
     * Writes a node's label.
     *
     * @param node the node
     * @return the label
     */
    GraphLabel label(T node);

    /**
     * Picks a node's style.
     *
     * @param node the node
     * @return the style
     */
    VertexStyle style(T node);
}
