package com.tonic.ui.graph.diagram;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** What a vertex stands for, and the label it is shown with. */
@Getter
@RequiredArgsConstructor
final class GraphVertex
{

    private final Object node;
    private final GraphLabel label;

    @Override
    public String toString()
    {
        return label.toString();
    }
}
