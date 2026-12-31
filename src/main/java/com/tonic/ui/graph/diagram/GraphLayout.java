package com.tonic.ui.graph.diagram;

import com.mxgraph.layout.mxCircleLayout;
import com.mxgraph.layout.mxOrganicLayout;
import com.mxgraph.view.mxGraph;

import javax.swing.SwingConstants;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** The ways to arrange the vertices of a graph. */
public enum GraphLayout
{
    HIERARCHICAL("Hierarchical"),
    ORGANIC("Organic"),
    CIRCULAR("Circular");

    private static final double RANK_SPACING = 80;
    private static final double VERTEX_SPACING = 35;

    private final String displayName;

    GraphLayout(String displayName)
    {
        this.displayName = displayName;
    }

    void arrange(mxGraph graph, BooleanSupplier cancelled)
    {
        Object parent = graph.getDefaultParent();
        switch (this)
        {
            case ORGANIC:
                new mxOrganicLayout(graph)
                {
                    @Override
                    protected double calcEnergyDelta(int index, double oldNodeDistribution, double oldEdgeDistance, double oldEdgeCrossing, double oldBorderLine, double oldEdgeLength, double oldAdditionalFactorsEnergy)
                    {
                        if (cancelled.getAsBoolean())
                        {
                            throw new CancellationException("layout");
                        }
                        return super.calcEnergyDelta(index, oldNodeDistribution, oldEdgeDistance, oldEdgeCrossing, oldBorderLine, oldEdgeLength, oldAdditionalFactorsEnergy);
                    }
                }.execute(parent);
                break;
            case CIRCULAR:
                new mxCircleLayout(graph).execute(parent);
                break;
            default:
                HierarchicalLayout layout = new HierarchicalLayout(graph, SwingConstants.NORTH, cancelled);
                layout.setInterRankCellSpacing(RANK_SPACING);
                layout.setIntraCellSpacing(VERTEX_SPACING);
                layout.execute(parent);
                break;
        }
    }

    @Override
    public String toString()
    {
        return displayName;
    }
}
