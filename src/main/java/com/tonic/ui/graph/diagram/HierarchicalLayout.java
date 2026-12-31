package com.tonic.ui.graph.diagram;

import com.mxgraph.layout.hierarchical.model.mxGraphAbstractHierarchyCell;
import com.mxgraph.layout.hierarchical.model.mxGraphHierarchyModel;
import com.mxgraph.layout.hierarchical.mxHierarchicalLayout;
import com.mxgraph.layout.hierarchical.stage.mxCoordinateAssignment;
import com.mxgraph.layout.hierarchical.stage.mxMedianHybridCrossingReduction;
import com.mxgraph.view.mxGraph;

import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** The hierarchical layout of the graph library, with the same result: made fit for large graphs, and to stop when it is no longer wanted. */
public final class HierarchicalLayout extends mxHierarchicalLayout
{

    private final BooleanSupplier cancelled;

    /**
     * Creates the layout.
     *
     * @param graph the graph to lay out
     * @param orientation the side the roots are on, as a SwingConstants compass direction
     * @param cancelled tells whether to stop, which throws a cancellation exception
     */
    public HierarchicalLayout(mxGraph graph, int orientation, BooleanSupplier cancelled)
    {
        super(graph, orientation);
        this.cancelled = cancelled;
    }

    private void stopIfCancelled()
    {
        if (cancelled.getAsBoolean())
        {
            throw new CancellationException("layout");
        }
    }

    @Override
    public Object[] getEdges(Object cell)
    {
        stopIfCancelled();
        return super.getEdges(cell);
    }

    @Override
    public void crossingStage(Object parent)
    {
        new CrossingReduction().execute(parent);
    }

    @Override
    public double placementStage(double initialX, Object parent)
    {
        Placement placement = new Placement(initialX);
        placement.setFineTuning(isFineTuning());
        placement.execute(parent);
        return placement.getLimitX() + getInterHierarchySpacing();
    }

    /** Orders the cells of each rank; counts the crossings between two ranks by the edges, where the library compares all places. */
    private final class CrossingReduction extends mxMedianHybridCrossingReduction
    {

        private CrossingReduction()
        {
            super(HierarchicalLayout.this);
        }

        @Override
        protected int calculateRankCrossing(int rank, mxGraphHierarchyModel model)
        {
            stopIfCancelled();
            Collection<mxGraphAbstractHierarchyCell> cells = model.ranks.get(rank);
            int[][] connections = new int[cells.size()][];
            for (mxGraphAbstractHierarchyCell cell : cells)
            {
                connections[cell.getGeneralPurposeVariable(rank)] = cell.getPreviousLayerConnectedCells(rank).stream().mapToInt(connected -> connected.getGeneralPurposeVariable(rank - 1)).distinct().toArray();
            }

            int[] ends = new int[model.ranks.get(rank - 1).size() + 1];
            int counted = 0;
            int crossings = 0;
            for (int[] places : connections)
            {
                for (int place : places)
                {
                    crossings += counted - endsUpTo(ends, place);
                }
                for (int place : places)
                {
                    addEnd(ends, place);
                }
                counted += places.length;
            }
            return crossings;
        }

        private void addEnd(int[] ends, int place)
        {
            for (int i = place + 1; i < ends.length; i += i & -i)
            {
                ends[i]++;
            }
        }

        private int endsUpTo(int[] ends, int place)
        {
            int sum = 0;
            for (int i = place + 1; i > 0; i -= i & -i)
            {
                sum += ends[i];
            }
            return sum;
        }
    }

    /** Places the cells of each rank; looks a cell's neighbours up, where the library searches the rank for it each time. */
    private final class Placement extends mxCoordinateAssignment
    {

        private final Map<Integer, mxGraphAbstractHierarchyCell[]> ranks = new HashMap<>();
        private final Map<Integer, Map<mxGraphAbstractHierarchyCell, Integer>> places = new HashMap<>();

        private Placement(double initialX)
        {
            super(HierarchicalLayout.this, HierarchicalLayout.this.getIntraCellSpacing(), HierarchicalLayout.this.getInterRankCellSpacing(), HierarchicalLayout.this.getOrientation(), initialX, getParallelEdgeSpacing());
        }

        @Override
        protected void rankMedianPosition(int rank, mxGraphHierarchyModel model, int nextRank)
        {
            stopIfCancelled();
            super.rankMedianPosition(rank, model, nextRank);
        }

        @Override
        protected boolean repositionValid(mxGraphHierarchyModel model, mxGraphAbstractHierarchyCell cell, int rank, double position)
        {
            stopIfCancelled();
            mxGraphAbstractHierarchyCell[] cells = ranks.computeIfAbsent(rank, r -> model.ranks.get(r).toArray(new mxGraphAbstractHierarchyCell[0]));
            Integer place = places.computeIfAbsent(rank, r -> placesOf(cells)).get(cell);
            if (place == null)
            {
                return false;
            }

            int current = cell.getGeneralPurposeVariable(rank);
            if (position < current && place > 0)
            {
                mxGraphAbstractHierarchyCell left = cells[place - 1];
                return left.getGeneralPurposeVariable(rank) + distance(left, cell) <= position;
            }
            if (position > current && place < cells.length - 1)
            {
                mxGraphAbstractHierarchyCell right = cells[place + 1];
                return right.getGeneralPurposeVariable(rank) - distance(right, cell) >= position;
            }
            return true;
        }

        private int distance(mxGraphAbstractHierarchyCell neighbour, mxGraphAbstractHierarchyCell cell)
        {
            return (int) neighbour.width / 2 + (int) intraCellSpacing + (int) cell.width / 2;
        }

        private Map<mxGraphAbstractHierarchyCell, Integer> placesOf(mxGraphAbstractHierarchyCell[] cells)
        {
            Map<mxGraphAbstractHierarchyCell, Integer> found = new IdentityHashMap<>();
            for (int i = 0; i < cells.length; i++)
            {
                found.put(cells[i], i);
            }
            return found;
        }
    }
}
