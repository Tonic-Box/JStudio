package com.tonic.ui.command;

import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.Dialog;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.util.Optional;

/** Runs commands by their keys, in the main window and in those torn out of it. Function keys go before what a table or a divider does with them; other keys are first for the component that is used. */
public final class CommandKeys
{
    private final CommandList commands;

    /**
     * Starts listening for the keys.
     *
     * @param commands the commands
     */
    public CommandKeys(CommandList commands)
    {
        this.commands = commands;
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(this::isTaken);
    }

    /**
     * Has the keys work in a window.
     *
     * @param window the window's root pane
     */
    public void bind(JRootPane window)
    {
        window.putClientProperty(CommandKeys.class, this);
        for (KeyStroke key : commands.getKeys())
        {
            if (!isFunctionKey(key.getKeyCode()))
            {
                window.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, key);
                window.getActionMap().put(key, new AbstractAction()
                {
                    @Override
                    public void actionPerformed(ActionEvent event)
                    {
                        commands.withKey(key).ifPresent(commands::run);
                    }
                });
            }
        }
    }

    private static boolean isFunctionKey(int code)
    {
        return code >= KeyEvent.VK_F1 && code <= KeyEvent.VK_F12;
    }

    private boolean isTaken(KeyEvent event)
    {
        if (!isFunctionKey(event.getKeyCode()) || isModalInFront())
        {
            return false;
        }
        Optional<Command> command = commands.withKey(KeyStroke.getKeyStroke(event.getKeyCode(), event.getModifiersEx())).filter(found -> found.isOverriding() || isBound(event));
        if (event.getID() == KeyEvent.KEY_PRESSED)
        {
            command.ifPresent(commands::run);
        }
        return command.isPresent();
    }

    private boolean isBound(KeyEvent event)
    {
        JRootPane window = SwingUtilities.getRootPane(event.getComponent());
        return window != null && window.getClientProperty(CommandKeys.class) == this;
    }

    private static boolean isModalInFront()
    {
        Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
        return active instanceof Dialog && active.isShowing() && ((Dialog) active).isModal();
    }
}
