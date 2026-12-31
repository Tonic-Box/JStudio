package com.tonic.ui.core.component;


import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import java.awt.Component;

/** A scroll pane without a border. */
public class ThemedJScrollPane extends JScrollPane
{

    /**
     * Creates a scroll pane.
     *
     * @param view what is scrolled
     */
    public ThemedJScrollPane(Component view)
    {
        super(view);
        setBorder(BorderFactory.createEmptyBorder());
    }
}
