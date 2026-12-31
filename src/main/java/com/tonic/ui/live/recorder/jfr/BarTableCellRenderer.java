package com.tonic.ui.live.recorder.jfr;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.function.DoubleFunction;

final class BarTableCellRenderer extends DefaultTableCellRenderer
{

    private final DoubleFunction<String> format;
    private final double max;
    private double value;
    private int rowIndex;
    private boolean selected;

    /**
     * Creates the renderer of one column.
     *
     * @param format writes a number, or null for a column of text
     * @param max the largest number of the column
     */
    BarTableCellRenderer(DoubleFunction<String> format, double max)
    {
        this.format = format;
        this.max = max;
        setOpaque(false);
        setHorizontalAlignment(format == null ? LEFT : RIGHT);
        setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
    }

    @Override
    public Component getTableCellRendererComponent(JTable table, Object cellValue, boolean isSelected, boolean hasFocus, int row, int column)
    {
        super.getTableCellRendererComponent(table, cellValue, isSelected, hasFocus, row, column);
        this.value = cellValue instanceof Number ? ((Number) cellValue).doubleValue() : 0;
        this.rowIndex = row;
        this.selected = isSelected;
        setText(format == null ? String.valueOf(cellValue) : format.apply(value));
        setForeground(JStudioTheme.getTextPrimary());
        return this;
    }

    @Override
    protected void paintComponent(Graphics g)
    {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        g2.setColor(selected ? JStudioTheme.getSelection() : rowBackground());
        g2.fillRect(0, 0, getWidth(), getHeight());

        if (max > 0 && value > 0)
        {
            int barWidth = (int) Math.round(getWidth() * Math.min(1.0, value / max));
            Color accent = JStudioTheme.getAccent();
            g2.setColor(new Color(accent.getRed(), accent.getGreen(), accent.getBlue(), selected ? 90 : 55));
            g2.fillRect(0, 2, barWidth, getHeight() - 4);
        }
        g2.dispose();
        super.paintComponent(g);
    }

    private Color rowBackground()
    {
        Color base = JStudioTheme.getBgSecondary();
        if (rowIndex % 2 == 0)
        {
            return base;
        }
        Color text = JStudioTheme.getTextPrimary();
        return mix(base, text, 0.05);
    }

    private static Color mix(Color a, Color b, double t)
    {
        return new Color((int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t), (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t), (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }
}
