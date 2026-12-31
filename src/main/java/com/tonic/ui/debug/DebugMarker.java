package com.tonic.ui.debug;

import javax.swing.Icon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

/** The marks the debugger puts beside lines of code. */
enum DebugMarker implements Icon
{
    BREAKPOINT,
    /** A breakpoint at which programs do not stop for now. */
    IDLE_BREAKPOINT,
    PAUSED;

    private static final int SIZE = 11;
    private static final int BAR_WIDTH = 2;
    private static final int BAR_HEIGHT = 6;
    private static final Color RED = new Color(0xE0, 0x4A, 0x40);
    private static final Color AMBER = new Color(0xF2, 0xB8, 0x0C);
    private static final Color DARK = new Color(0x2A, 0x22, 0x00);

    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y)
    {
        Graphics2D canvas = (Graphics2D) graphics.create();
        canvas.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        canvas.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        canvas.setColor(this == PAUSED ? AMBER : RED);
        if (this == IDLE_BREAKPOINT)
        {
            canvas.setStroke(new BasicStroke(1.5f));
            canvas.drawOval(x + 1, y + 1, SIZE - 3, SIZE - 3);
        }
        else
        {
            canvas.fillOval(x, y, SIZE, SIZE);
        }
        if (this == PAUSED)
        {
            int top = y + (SIZE - BAR_HEIGHT) / 2;
            canvas.setColor(DARK);
            canvas.fillRect(x + SIZE / 2 - BAR_WIDTH, top, BAR_WIDTH, BAR_HEIGHT);
            canvas.fillRect(x + SIZE / 2 + 1, top, BAR_WIDTH, BAR_HEIGHT);
        }
        canvas.dispose();
    }

    @Override
    public int getIconWidth()
    {
        return SIZE;
    }

    @Override
    public int getIconHeight()
    {
        return SIZE;
    }
}
