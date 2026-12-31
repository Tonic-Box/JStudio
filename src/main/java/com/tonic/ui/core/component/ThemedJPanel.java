package com.tonic.ui.core.component;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.JPanel;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.LayoutManager;

/** A panel with one of the background colors of the theme. */
public class ThemedJPanel extends JPanel
{

    /** The background colors, from the farthest to the nearest. */
    public enum BackgroundStyle
    {
        PRIMARY(JStudioTheme.getBgPrimary()),
        SECONDARY(JStudioTheme.getBgSecondary()),
        TERTIARY(JStudioTheme.getBgTertiary()),
        SURFACE(JStudioTheme.getBgSurface());

        private final Color color;

        BackgroundStyle(Color color)
        {
            this.color = color;
        }
    }

    /** Creates a panel with the primary background and a flow layout. */
    public ThemedJPanel()
    {
        this(BackgroundStyle.PRIMARY);
    }

    /**
     * Creates a panel with a flow layout.
     *
     * @param style the background
     */
    public ThemedJPanel(BackgroundStyle style)
    {
        this(style, new FlowLayout());
    }

    /**
     * Creates a panel with the primary background.
     *
     * @param layout the layout, or null for none
     */
    public ThemedJPanel(LayoutManager layout)
    {
        this(BackgroundStyle.PRIMARY, layout);
    }

    /**
     * Creates a panel.
     *
     * @param style the background
     * @param layout the layout, or null for none
     */
    public ThemedJPanel(BackgroundStyle style, LayoutManager layout)
    {
        super(layout);
        setBackground(style.color);
    }
}
