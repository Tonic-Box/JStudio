package com.tonic.ui.editor.resource;

import com.tonic.model.ResourceEntryModel;
import com.tonic.ui.editor.view.AbstractEditorView;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToolBar;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;

/** A zoomable view of an image resource over a checkerboard, with zoom controls and a size readout. */
public class ImageResourceView extends AbstractEditorView
{

    private final ResourceEntryModel resource;
    private final Canvas canvas = new Canvas();
    private final JScrollPane scrollPane;
    private final JLabel infoLabel;
    private BufferedImage originalImage;
    private double zoomFactor = 1.0;

    private static final double ZOOM_INCREMENT = 0.25;
    private static final double MIN_ZOOM = 0.1;
    private static final double MAX_ZOOM = 10.0;
    private static final Color LIGHT = new Color(200, 200, 200);
    private static final Color DARK = new Color(150, 150, 150);

    /**
     * Creates the view; the image is decoded when it is shown, at 100 percent.
     *
     * @param resource the image resource to show
     */
    public ImageResourceView(ResourceEntryModel resource)
    {
        this.resource = resource;

        add(createToolbar(), BorderLayout.NORTH);

        scrollPane = new JScrollPane(canvas);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        scrollPane.getViewport().setBackground(JStudioTheme.getBgTertiary());
        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);

        infoLabel = new JLabel();
        infoLabel.setForeground(JStudioTheme.getTextSecondary());
        infoLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        add(infoLabel, BorderLayout.SOUTH);
    }

    private JToolBar createToolbar()
    {
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);
        tb.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        JButton zoomInBtn = new JButton(Icons.getIcon("zoom_in", 16));
        zoomInBtn.setToolTipText("Zoom In");
        zoomInBtn.setFocusable(false);
        zoomInBtn.setBorderPainted(false);
        zoomInBtn.setContentAreaFilled(false);
        zoomInBtn.addActionListener(e -> zoomIn());
        tb.add(zoomInBtn);

        JButton zoomOutBtn = new JButton(Icons.getIcon("zoom_out", 16));
        zoomOutBtn.setToolTipText("Zoom Out");
        zoomOutBtn.setFocusable(false);
        zoomOutBtn.setBorderPainted(false);
        zoomOutBtn.setContentAreaFilled(false);
        zoomOutBtn.addActionListener(e -> zoomOut());
        tb.add(zoomOutBtn);

        JButton fitBtn = new JButton(Icons.getIcon("fit", 16));
        fitBtn.setToolTipText("Fit to Window");
        fitBtn.setFocusable(false);
        fitBtn.setBorderPainted(false);
        fitBtn.setContentAreaFilled(false);
        fitBtn.addActionListener(e -> fitToWindow());
        tb.add(fitBtn);

        JButton actualSizeBtn = new JButton(Icons.getIcon("actual_size", 16));
        actualSizeBtn.setToolTipText("Actual Size (100%)");
        actualSizeBtn.setFocusable(false);
        actualSizeBtn.setBorderPainted(false);
        actualSizeBtn.setContentAreaFilled(false);
        actualSizeBtn.addActionListener(e -> actualSize());
        tb.add(actualSizeBtn);

        return tb;
    }

    @Override
    protected void startLoading()
    {
        load("Reading the image...", load -> decode(), image ->
        {
            originalImage = image;
            showZoom();
        });
    }

    private BufferedImage decode() throws IOException
    {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(resource.getData()));
        if (image == null)
        {
            throw new IOException("The format of " + resource.getName() + " is not supported");
        }
        return image;
    }

    private void showZoom()
    {
        if (originalImage != null)
        {
            infoLabel.setText(String.format("%s | %dx%d | %s | Zoom: %.0f%%", resource.getName(), originalImage.getWidth(), originalImage.getHeight(), resource.getFormattedSize(), zoomFactor * 100));
            canvas.revalidate();
            canvas.repaint();
        }
    }

    /** Zooms in one 25 percent step, up to 1000 percent. */
    public void zoomIn()
    {
        if (zoomFactor < MAX_ZOOM)
        {
            zoomFactor = Math.min(MAX_ZOOM, zoomFactor + ZOOM_INCREMENT);
            showZoom();
        }
    }

    /** Zooms out one 25 percent step, down to 10 percent. */
    public void zoomOut()
    {
        if (zoomFactor > MIN_ZOOM)
        {
            zoomFactor = Math.max(MIN_ZOOM, zoomFactor - ZOOM_INCREMENT);
            showZoom();
        }
    }

    /** Zooms so the whole image fits the viewport with a small margin; does nothing when no image loaded. */
    public void fitToWindow()
    {
        if (originalImage == null) return;

        Dimension viewSize = scrollPane.getViewport().getSize();
        double widthRatio = (double) viewSize.width / originalImage.getWidth();
        double heightRatio = (double) viewSize.height / originalImage.getHeight();
        zoomFactor = Math.min(widthRatio, heightRatio) * 0.95;
        zoomFactor = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoomFactor));
        showZoom();
    }

    /** Resets the zoom to 100 percent. */
    public void actualSize()
    {
        zoomFactor = 1.0;
        showZoom();
    }

    /** Draws the part of the image that is in view, scaled, over a checkerboard. */
    private final class Canvas extends JPanel
    {

        private static final int TILE = 10;

        @Override
        public Dimension getPreferredSize()
        {
            return originalImage == null ? new Dimension() : new Dimension((int) (originalImage.getWidth() * zoomFactor), (int) (originalImage.getHeight() * zoomFactor));
        }

        @Override
        protected void paintComponent(Graphics g)
        {
            paintCheckerboard(g);
            if (originalImage != null)
            {
                Dimension size = getPreferredSize();
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, zoomFactor < 1 ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
                g2.drawImage(originalImage, (getWidth() - size.width) / 2, (getHeight() - size.height) / 2, size.width, size.height, null);
                g2.dispose();
            }
        }

        private void paintCheckerboard(Graphics g)
        {
            Rectangle clip = g.getClipBounds();
            for (int y = clip.y / TILE; y * TILE < clip.y + clip.height; y++)
            {
                for (int x = clip.x / TILE; x * TILE < clip.x + clip.width; x++)
                {
                    g.setColor((x + y) % 2 == 0 ? LIGHT : DARK);
                    g.fillRect(x * TILE, y * TILE, TILE, TILE);
                }
            }
        }
    }
}
