package com.tonic.ui.dialog;

import javax.swing.JComponent;
import javax.swing.JDialog;
import java.awt.Dimension;
import java.awt.Window;
import java.util.function.Supplier;

/** A dialog around one panel. It is made when it is first opened and is the same until it is closed for good. */
final class ToolDialog<P extends JComponent>
{
    private final Window owner;
    private final String title;
    private final Dimension size;
    private final Supplier<P> maker;
    private JDialog dialog;
    private P panel;

    ToolDialog(Window owner, String title, Dimension size, Supplier<P> maker)
    {
        this.owner = owner;
        this.title = title;
        this.size = size;
        this.maker = maker;
    }

    P open()
    {
        if (dialog == null)
        {
            panel = maker.get();
            dialog = new JDialog(owner, title);
            dialog.setSize(size);
            dialog.setLocationRelativeTo(owner);
            dialog.add(panel);
        }
        dialog.setVisible(true);
        dialog.toFront();
        return panel;
    }

    void close()
    {
        if (dialog != null)
        {
            dialog.dispose();
            dialog = null;
            panel = null;
        }
    }
}
