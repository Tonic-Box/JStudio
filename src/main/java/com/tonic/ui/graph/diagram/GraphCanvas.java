package com.tonic.ui.graph.diagram;

import com.mxgraph.model.mxICell;
import com.mxgraph.swing.mxGraphComponent;
import com.mxgraph.swing.view.mxInteractiveCanvas;
import com.mxgraph.util.mxCellRenderer;
import com.mxgraph.util.mxRectangle;
import com.mxgraph.view.mxGraph;
import com.tonic.ui.file.FileExports;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JOptionPane;
import javax.swing.JViewport;
import javax.swing.SwingUtilities;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Point;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;
import javax.swing.BorderFactory;

/** Shows a graph, which can be dragged around, zoomed with the mouse wheel and saved as an image. */
public final class GraphCanvas extends mxGraphComponent
{

    private static final int MARGIN = 60;
    private static final double LARGEST_FIT = 2.0;
    private static final double MAX_PIXELS = 50_000_000;

    private boolean fitPending;

    /** Creates the canvas with an empty graph. */
    public GraphCanvas()
    {
        super(new ReadOnlyGraph());
        setConnectable(false);
        setDragEnabled(false);
        setToolTips(true);
        setBorder(BorderFactory.createEmptyBorder());

        Mouse mouse = new Mouse();
        getGraphControl().addMouseListener(mouse);
        getGraphControl().addMouseMotionListener(mouse);
        getGraphControl().addMouseWheelListener(mouse);
        addComponentListener(new ComponentAdapter()
        {
            @Override
            public void componentResized(ComponentEvent e)
            {
                if (fitPending)
                {
                    SwingUtilities.invokeLater(GraphCanvas.this::fit);
                }
            }
        });
    }

    @Override
    public mxInteractiveCanvas createCanvas()
    {
        return new LabelCanvas();
    }

    /**
     * Colors what is behind the graph.
     *
     * @param color the color
     */
    public void setBackdrop(Color color)
    {
        setBackground(color);
        getViewport().setBackground(color);
    }

    /**
     * Shows a graph as large as fits, once the canvas has a size.
     *
     * @param graph the graph
     */
    public void showFitted(mxGraph graph)
    {
        setGraph(graph);
        fitPending = true;
        fit();
    }

    /**
     * Shows a graph as large as the one before, with its first vertex in view.
     *
     * @param graph the graph
     */
    public void showStart(mxGraph graph)
    {
        setGraph(graph);
        if (graph.getModel().getChildCount(graph.getDefaultParent()) > 0)
        {
            Object first = graph.getModel().getChildAt(graph.getDefaultParent(), 0);
            SwingUtilities.invokeLater(() -> scrollCellToVisible(first, true));
        }
    }

    /** Zooms so that the whole graph can be seen; a small graph is not blown up. */
    public void fit()
    {
        double scale = getGraph().getView().getScale();
        mxRectangle bounds = getGraph().getGraphBounds();
        Dimension space = getViewport().getExtentSize();
        if (bounds.getWidth() > 0 && bounds.getHeight() > 0 && space.width > 0 && space.height > 0)
        {
            fitPending = false;
            zoomTo(Math.min(LARGEST_FIT, Math.min(space.width / (bounds.getWidth() / scale + MARGIN), space.height / (bounds.getHeight() / scale + MARGIN))), false);
        }
    }

    /**
     * Listens for double clicks on vertices.
     *
     * @param action receives the node the vertex stands for
     */
    public void onOpen(Consumer<Object> action)
    {
        getGraphControl().addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                Object cell = e.getClickCount() == 2 ? getCellAt(e.getX(), e.getY()) : null;
                Object value = cell == null ? null : ((mxICell) cell).getValue();
                if (value instanceof GraphVertex)
                {
                    action.accept(((GraphVertex) value).getNode());
                }
            }
        });
    }

    /**
     * Asks for a file and saves the graph to it as a PNG image.
     *
     * @param title the dialog title
     * @param name the suggested file name
     */
    public void savePng(String title, String name)
    {
        mxRectangle bounds = getGraph().getGraphBounds();
        if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0)
        {
            JOptionPane.showMessageDialog(this, "There is no graph to export yet.", title, JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        double scale = getGraph().getView().getScale();
        double area = bounds.getWidth() / scale * bounds.getHeight() / scale;
        mxGraph copy = new ReadOnlyGraph(getGraph().getModel(), getGraph().getStylesheet());
        FileExports.savePng(this, title, name, () -> image(copy, Math.min(LARGEST_FIT, Math.sqrt(MAX_PIXELS / area))));
    }

    private static BufferedImage image(mxGraph graph, double scale)
    {
        return mxCellRenderer.createBufferedImage(graph, null, scale, JStudioTheme.getBgPrimary(), true, null, new LabelCanvas());
    }

    /** Drags the graph around and zooms it. */
    private final class Mouse extends MouseAdapter
    {

        private Point start;
        private Point position;

        @Override
        public void mousePressed(MouseEvent e)
        {
            if (SwingUtilities.isLeftMouseButton(e))
            {
                start = e.getLocationOnScreen();
                position = getViewport().getViewPosition();
                getGraphControl().setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
            }
        }

        @Override
        public void mouseReleased(MouseEvent e)
        {
            start = null;
            getGraphControl().setCursor(Cursor.getDefaultCursor());
        }

        @Override
        public void mouseDragged(MouseEvent e)
        {
            if (start != null)
            {
                JViewport viewport = getViewport();
                Dimension view = viewport.getViewSize();
                Dimension extent = viewport.getExtentSize();
                Point now = e.getLocationOnScreen();
                int x = Math.max(0, Math.min(position.x + start.x - now.x, view.width - extent.width));
                int y = Math.max(0, Math.min(position.y + start.y - now.y, view.height - extent.height));
                viewport.setViewPosition(new Point(x, y));
            }
        }

        @Override
        public void mouseWheelMoved(MouseWheelEvent e)
        {
            if (e.getWheelRotation() < 0)
            {
                zoomIn();
            }
            else
            {
                zoomOut();
            }
            e.consume();
        }
    }
}
