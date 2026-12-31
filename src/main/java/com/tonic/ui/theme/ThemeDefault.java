package com.tonic.ui.theme;

import javax.swing.plaf.ColorUIResource;
import java.awt.Color;

/** A theme color that components have as long as they are not given another. */
final class ThemeDefault extends ColorUIResource
{

    private final transient Color color;

    ThemeDefault(Color color)
    {
        super(0);
        this.color = color;
    }

    @Override
    public int getRGB()
    {
        return color.getRGB();
    }

    @Override
    public int hashCode()
    {
        return color.hashCode();
    }

    @Override
    public boolean equals(Object other)
    {
        return color.equals(other);
    }
}
