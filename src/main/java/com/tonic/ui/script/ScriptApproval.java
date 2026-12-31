package com.tonic.ui.script;

import com.tonic.script.store.Script;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.editor.source.JavaEditorFactory;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.Window;
import java.lang.reflect.InvocationTargetException;
import java.util.Arrays;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rtextarea.RTextScrollPane;

/** Asks the user whether a plugin may run a script that could do anything. */
public final class ScriptApproval
{

    private ScriptApproval()
    {
    }

    /**
     * Shows a script and asks whether it may run, and waits for the answer. Without a window to ask in it may not.
     *
     * @param pluginId the plugin that wants to run it
     * @param script the script
     * @return whether the user agreed
     */
    public static boolean isGiven(String pluginId, Script script)
    {
        if (SwingUtilities.isEventDispatchThread())
        {
            return ask(pluginId, script);
        }
        boolean[] given = new boolean[1];
        try
        {
            SwingUtilities.invokeAndWait(() -> given[0] = ask(pluginId, script));
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
            return false;
        }
        catch (InvocationTargetException e)
        {
            throw new IllegalStateException(e.getCause());
        }
        return given[0];
    }

    private static boolean ask(String pluginId, Script script)
    {
        Frame window = Arrays.stream(Frame.getFrames()).filter(Window::isShowing).findFirst().orElse(null);
        if (window == null)
        {
            return false;
        }
        RSyntaxTextArea source = JavaEditorFactory.createEditor(false);
        source.setSyntaxEditingStyle(ScriptSyntax.styleOf(script.getLanguage()));
        source.setText(script.getContent());
        source.setCaretPosition(0);
        RTextScrollPane scrollPane = JavaEditorFactory.createScrollPane(source);
        scrollPane.setPreferredSize(new Dimension(760, 420));

        ThemedJPanel message = new ThemedJPanel(ThemedJPanel.BackgroundStyle.PRIMARY, new BorderLayout(0, UIConstants.SPACING_SMALL));
        message.add(new JLabel("The plugin " + pluginId + " wants to run this Groovy script, which can do anything a program on this computer can."), BorderLayout.NORTH);
        message.add(scrollPane, BorderLayout.CENTER);
        String[] options = {"Run", "Don't Run"};
        return JOptionPane.showOptionDialog(window, message, "Run Groovy Script?", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[1]) == 0;
    }
}
