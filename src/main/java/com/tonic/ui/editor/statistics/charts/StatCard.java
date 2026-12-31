package com.tonic.ui.editor.statistics.charts;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

/** A rounded card showing one figure and its label, with an accent colour and a hover highlight. */
public class StatCard extends JPanel
{

    private String value;
    private final String label;
    private final Color accentColor;
    private boolean hovered = false;

    private static final int ARC_SIZE = 12;

    /**
     * Creates a card.
     *
     * @param value the figure shown large
     * @param label the caption under the figure
     * @param accentColor the card's accent colour
     */
    public StatCard(String value, String label, Color accentColor)
    {
        this.value = value;
        this.label = label;
        this.accentColor = accentColor;

        setOpaque(false);
        setPreferredSize(new Dimension(140, 80));
        setMinimumSize(new Dimension(120, 70));

        addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                hovered = true;
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                hovered = false;
                repaint();
            }
        });
    }

    /**
     * Replaces the figure.
     *
     * @param value the figure shown large
     */
    public void setValue(String value)
    {
        this.value = value;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g)
    {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();

        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);

        int w = getWidth();
        int h = getHeight();

        RoundRectangle2D.Float bg = new RoundRectangle2D.Float(1, 1, w - 2, h - 2, ARC_SIZE, ARC_SIZE);

        Color bgColor = hovered ? brighten(JStudioTheme.getBgSecondary(), 1.1f) : JStudioTheme.getBgSecondary();
        g2.setColor(bgColor);
        g2.fill(bg);

        g2.setColor(JStudioTheme.getBorder());
        g2.setStroke(new BasicStroke(1f));
        g2.draw(bg);

        g2.setColor(accentColor);
        Font valueFont = JStudioTheme.getCodeFont(24).deriveFont(Font.BOLD);
        g2.setFont(valueFont);

        FontMetrics valueFm = g2.getFontMetrics();
        int valueWidth = valueFm.stringWidth(value);
        int valueX = (w - valueWidth) / 2;
        int valueY = h / 2;
        g2.drawString(value, valueX, valueY);

        g2.setColor(JStudioTheme.getTextSecondary());
        Font labelFont = JStudioTheme.getCodeFont(11);
        g2.setFont(labelFont);

        FontMetrics labelFm = g2.getFontMetrics();
        int labelWidth = labelFm.stringWidth(label);
        int labelX = (w - labelWidth) / 2;
        int labelY = valueY + valueFm.getDescent() + labelFm.getAscent() + 4;
        g2.drawString(label, labelX, labelY);

        g2.dispose();
    }

    private Color brighten(Color color, float factor)
    {
        int r = Math.min(255, (int) (color.getRed() * factor));
        int g = Math.min(255, (int) (color.getGreen() * factor));
        int b = Math.min(255, (int) (color.getBlue() * factor));
        return new Color(r, g, b);
    }
}
