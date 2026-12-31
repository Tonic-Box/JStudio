package com.tonic.ui.script;

import java.awt.Frame;
import javax.swing.JDialog;
import lombok.Getter;

/** The window of the script editor. Closing it only hides it, so that nothing typed is lost. */
@Getter
public final class ScriptEditorDialog extends JDialog
{

    private final ScriptEditorPanel editorPanel = new ScriptEditorPanel();

    /**
     * Creates the window, which is not shown yet.
     *
     * @param owner the window it belongs to
     */
    public ScriptEditorDialog(Frame owner)
    {
        super(owner, "Script Editor", false);
        setContentPane(editorPanel);
        setSize(1200, 800);
        setLocationRelativeTo(owner);
        setDefaultCloseOperation(HIDE_ON_CLOSE);
    }
}
