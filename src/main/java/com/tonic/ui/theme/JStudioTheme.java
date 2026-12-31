package com.tonic.ui.theme;

import java.awt.Color;
import java.awt.Font;

/** The colors and fonts of the user interface and the graphs. A color given to a component once follows a change of the theme. */
public final class JStudioTheme
{

    private static final Color BG_PRIMARY = new ThemeColor(Theme::getBgPrimary);
    private static final Color BG_SECONDARY = new ThemeColor(Theme::getBgSecondary);
    private static final Color BG_TERTIARY = new ThemeColor(Theme::getBgTertiary);
    private static final Color BG_SURFACE = new ThemeColor(Theme::getBgSurface);
    private static final Color TEXT_PRIMARY = new ThemeColor(Theme::getTextPrimary);
    private static final Color TEXT_SECONDARY = new ThemeColor(Theme::getTextSecondary);
    private static final Color TEXT_DISABLED = new ThemeColor(Theme::getTextDisabled);
    private static final Color ACCENT = new ThemeColor(Theme::getAccent);
    private static final Color ACCENT_SECONDARY = new ThemeColor(Theme::getAccentSecondary);
    private static final Color SUCCESS = new ThemeColor(Theme::getSuccess);
    private static final Color WARNING = new ThemeColor(Theme::getWarning);
    private static final Color ERROR = new ThemeColor(Theme::getError);
    private static final Color INFO = new ThemeColor(Theme::getInfo);
    private static final Color SELECTION = new ThemeColor(Theme::getSelection);
    private static final Color HOVER = new ThemeColor(Theme::getHover);
    private static final Color LINE_HIGHLIGHT = new ThemeColor(Theme::getLineHighlight);
    private static final Color LINK_HIGHLIGHT = new ThemeColor(theme -> seeThrough(theme.getAccent()));
    private static final Color BORDER = new ThemeColor(Theme::getBorder);
    private static final Color GRAPH_NODE_FILL = new ThemeColor(Theme::getGraphNodeFill);
    private static final Color GRAPH_NODE_STROKE = new ThemeColor(Theme::getGraphNodeStroke);

    private JStudioTheme()
    {
    }

    private static Color seeThrough(Color color)
    {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), 130);
    }

    /** @return the background of the main content and editor areas */
    public static Color getBgPrimary()
    {
        return BG_PRIMARY;
    }

    /** @return the background of side panels, trees, lists, tables and menus */
    public static Color getBgSecondary()
    {
        return BG_SECONDARY;
    }

    /** @return the background of input fields, combo boxes and table headers */
    public static Color getBgTertiary()
    {
        return BG_TERTIARY;
    }

    /** @return the background of raised surfaces such as tooltips; also the base of scrollbar thumbs */
    public static Color getBgSurface()
    {
        return BG_SURFACE;
    }

    /** @return the foreground of ordinary text */
    public static Color getTextPrimary()
    {
        return TEXT_PRIMARY;
    }

    /** @return the foreground of muted text such as labels, headers and titles */
    public static Color getTextSecondary()
    {
        return TEXT_SECONDARY;
    }

    /** @return the foreground of disabled text */
    public static Color getTextDisabled()
    {
        return TEXT_DISABLED;
    }

    /** @return the primary accent color for highlights, focus underlines and primary buttons */
    public static Color getAccent()
    {
        return ACCENT;
    }

    /** @return the secondary accent color */
    public static Color getAccentSecondary()
    {
        return ACCENT_SECONDARY;
    }

    /** @return the color for success states */
    public static Color getSuccess()
    {
        return SUCCESS;
    }

    /** @return the color for warnings */
    public static Color getWarning()
    {
        return WARNING;
    }

    /** @return the color for errors */
    public static Color getError()
    {
        return ERROR;
    }

    /** @return the color for informational messages */
    public static Color getInfo()
    {
        return INFO;
    }

    /** @return the background of selected items and text */
    public static Color getSelection()
    {
        return SELECTION;
    }

    /** @return the background of hovered items */
    public static Color getHover()
    {
        return HOVER;
    }

    /** @return the background of the current-line highlight in code views */
    public static Color getLineHighlight()
    {
        return LINE_HIGHLIGHT;
    }

    /**
     * Highlight for a line linked across the dual view's panes, stronger than the current-line highlight.
     *
     * @return the accent color at alpha 130
     */
    public static Color getLinkHighlight()
    {
        return LINK_HIGHLIGHT;
    }

    /** @return the color of ordinary borders, separators and grid lines */
    public static Color getBorder()
    {
        return BORDER;
    }

    /** @return the fill of an ordinary graph node */
    public static Color getGraphNodeFill()
    {
        return GRAPH_NODE_FILL;
    }

    /** @return the outline of an ordinary graph node */
    public static Color getGraphNodeStroke()
    {
        return GRAPH_NODE_STROKE;
    }

    /**
     * The current theme's monospace font for code views.
     *
     * @param size the point size
     * @return the font
     */
    public static Font getCodeFont(int size)
    {
        return ThemeManager.getInstance().getCurrentTheme().getCodeFont(size);
    }

    /**
     * The current theme's font for ordinary UI text.
     *
     * @param size the point size
     * @return the font
     */
    public static Font getUIFont(int size)
    {
        return ThemeManager.getInstance().getCurrentTheme().getUIFont(size);
    }
}
