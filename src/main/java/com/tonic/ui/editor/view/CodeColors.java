package com.tonic.ui.editor.view;

import com.tonic.ui.theme.JStudioTheme;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxScheme;
import org.fife.ui.rsyntaxtextarea.Token;
import org.fife.ui.rtextarea.Gutter;
import org.fife.ui.rtextarea.RTextScrollPane;

import java.awt.Color;

/** Gives code areas the colors of the theme. */
public final class CodeColors
{

    private CodeColors()
    {
    }

    /**
     * Colors a code area and the plain text in it.
     *
     * @param area the code area
     */
    public static void apply(RSyntaxTextArea area)
    {
        area.setBackground(JStudioTheme.getBgTertiary());
        area.setForeground(JStudioTheme.getTextPrimary());
        area.setCaretColor(JStudioTheme.getTextPrimary());
        area.setSelectionColor(JStudioTheme.getSelection());
        area.setCurrentLineHighlightColor(JStudioTheme.getLineHighlight());
        area.setFadeCurrentLineHighlight(true);
        area.setMatchedBracketBGColor(JStudioTheme.getSelection());
        area.setMatchedBracketBorderColor(JStudioTheme.getAccent());

        SyntaxScheme scheme = area.getSyntaxScheme();
        set(scheme, Token.IDENTIFIER, JStudioTheme.getTextPrimary());
        set(scheme, Token.WHITESPACE, JStudioTheme.getTextPrimary());
        set(scheme, Token.SEPARATOR, JStudioTheme.getTextSecondary());
    }

    /**
     * Colors the line numbers beside a code area.
     *
     * @param scrollPane the scroll pane with the code area
     */
    public static void apply(RTextScrollPane scrollPane)
    {
        Gutter gutter = scrollPane.getGutter();
        gutter.setBackground(JStudioTheme.getBgSecondary());
        gutter.setLineNumberColor(JStudioTheme.getTextSecondary());
        gutter.setBorderColor(JStudioTheme.getBorder());
    }

    /**
     * Colors one kind of token.
     *
     * @param scheme the colors of the code area
     * @param tokenType the kind of token
     * @param color its color
     */
    public static void set(SyntaxScheme scheme, int tokenType, Color color)
    {
        if (scheme.getStyle(tokenType) != null)
        {
            scheme.getStyle(tokenType).foreground = color;
        }
    }
}
