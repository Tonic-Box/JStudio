package com.tonic.ui.theme;

import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JTextField;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

/** The looks that buttons, text fields and borders have in many places; their colors follow the theme. */
public final class ThemeStyles
{

    private ThemeStyles()
    {
    }

    /**
     * Gives a button a line around it, and the accent color if it is the one that confirms.
     *
     * @param button the button
     * @param primary true for the button that confirms
     */
    public static void styleButton(JButton button, boolean primary)
    {
        if (primary)
        {
            button.setBackground(JStudioTheme.getAccent());
            button.setForeground(Color.WHITE);
        }
        button.setFocusPainted(false);
        button.setBorder(themedInputBorder(6, 16, 6, 16));
    }

    /**
     * Styles a single-line input field with the secondary background, code font and themed field border.
     *
     * @param field the field
     */
    public static void styleTextField(JTextField field)
    {
        field.setBackground(JStudioTheme.getBgSecondary());
        field.setBorder(themedInputBorder(5, 8, 5, 8));
        field.setFont(JStudioTheme.getCodeFont(12));
    }

    /**
     * Creates a 1 pixel theme-colored line border with empty padding inside it.
     *
     * @param top the top padding
     * @param left the left padding
     * @param bottom the bottom padding
     * @param right the right padding
     * @return a new border
     */
    public static Border themedInputBorder(int top, int left, int bottom, int right)
    {
        return BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(top, left, bottom, right));
    }

    /**
     * Adds a listener for borderless icon buttons that fills the content area with the hover color on mouse enter and unfills it on exit.
     *
     * @param button the button
     * @return the installed listener, for callers that need to remove it
     */
    public static MouseAdapter addFillHoverEffect(AbstractButton button)
    {
        MouseAdapter adapter = new MouseAdapter()
        {
            @Override
            public void mouseEntered(MouseEvent e)
            {
                button.setContentAreaFilled(true);
                button.setBackground(JStudioTheme.getHover());
            }

            @Override
            public void mouseExited(MouseEvent e)
            {
                button.setContentAreaFilled(false);
            }
        };
        button.addMouseListener(adapter);
        return adapter;
    }
}
