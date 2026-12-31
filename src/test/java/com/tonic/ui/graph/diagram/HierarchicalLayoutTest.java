package com.tonic.ui.graph.diagram;

import com.mxgraph.layout.hierarchical.mxHierarchicalLayout;
import com.mxgraph.model.mxCell;
import com.mxgraph.model.mxGeometry;
import com.mxgraph.view.mxGraph;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.swing.SwingConstants;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HierarchicalLayoutTest
{

    private static mxGraph graph()
    {
        mxGraph graph = new mxGraph();
        Random random = new Random(7);
        Object[] vertices = new Object[80];
        for (int i = 0; i < vertices.length; i++)
        {
            vertices[i] = graph.insertVertex(graph.getDefaultParent(), null, "", 0, 0, 40 + random.nextInt(150), 20 + random.nextInt(60));
        }
        for (int i = 0; i < 200; i++)
        {
            graph.insertEdge(graph.getDefaultParent(), null, "", vertices[random.nextInt(vertices.length)], vertices[random.nextInt(vertices.length)]);
        }
        return graph;
    }

    private static List<String> places(mxGraph graph)
    {
        return Arrays.stream(graph.getChildCells(graph.getDefaultParent())).map(cell -> ((mxCell) cell).getGeometry()).map(HierarchicalLayoutTest::describe).collect(Collectors.toList());
    }

    private static String describe(mxGeometry geometry)
    {
        return geometry.getX() + " " + geometry.getY() + " " + geometry.getPoints();
    }

    @Test
    @DisplayName("places everything where the library's layout does")
    void sameAsTheLibrary()
    {
        mxGraph expected = graph();
        mxGraph actual = graph();

        new mxHierarchicalLayout(expected).execute(expected.getDefaultParent());
        new HierarchicalLayout(actual, SwingConstants.NORTH, () -> false).execute(actual.getDefaultParent());

        assertEquals(places(expected), places(actual));
    }

    @Test
    void stopsWhenCancelled()
    {
        mxGraph graph = graph();
        assertThrows(CancellationException.class, () -> new HierarchicalLayout(graph, SwingConstants.NORTH, () -> true).execute(graph.getDefaultParent()));
    }
}
