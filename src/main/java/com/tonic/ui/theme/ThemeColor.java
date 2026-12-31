package com.tonic.ui.theme;

import java.awt.Color;
import java.util.function.Function;

/** A color that always is that of the current theme, so whatever was given it once follows a change of the theme. */
final class ThemeColor extends Color
{

    private final transient Function<Theme, Color> source;

    ThemeColor(Function<Theme, Color> source)
    {
        super(0);
        this.source = source;
    }

    @Override
    public int getRGB()
    {
        return source.apply(ThemeManager.getInstance().getCurrentTheme()).getRGB();
    }

    @Override
    public int hashCode()
    {
        return getRGB();
    }

    @Override
    public boolean equals(Object other)
    {
        return other instanceof Color && ((Color) other).getRGB() == getRGB();
    }
}
