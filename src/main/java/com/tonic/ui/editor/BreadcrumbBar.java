package com.tonic.ui.editor;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.Color;
import java.awt.FlowLayout;

/** The bar above a class's views that shows its package and name. */
public class BreadcrumbBar extends JPanel
{

    /** Creates an empty bar. */
    public BreadcrumbBar()
    {
        super(new FlowLayout(FlowLayout.LEFT, 0, 0));
    }

    /**
     * Shows a class.
     *
     * @param className the class's internal name, with slashes
     */
    public void show(String className)
    {
        setBackground(JStudioTheme.getBgSecondary());
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()), BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        removeAll();
        int name = className.lastIndexOf('/') + 1;
        for (String part : className.substring(0, name).split("/"))
        {
            if (!part.isEmpty())
            {
                addPart(part, JStudioTheme.getTextPrimary());
                addPart(" > ", JStudioTheme.getTextSecondary());
            }
        }
        addPart(className.substring(name), JStudioTheme.getAccent());
        revalidate();
        repaint();
    }

    private void addPart(String text, Color color)
    {
        JLabel label = new JLabel(text);
        label.putClientProperty("html.disable", true);
        label.setForeground(color);
        label.setFont(JStudioTheme.getUIFont(11));
        add(label);
    }
}
