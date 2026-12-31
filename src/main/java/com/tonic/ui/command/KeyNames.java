package com.tonic.ui.command;

import javax.swing.KeyStroke;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Map;

/** How keys are called in tooltips and lists. */
public final class KeyNames
{
    private static final Map<Integer, String> SIGNS = Map.of(KeyEvent.VK_EQUALS, "=", KeyEvent.VK_MINUS, "-", KeyEvent.VK_COMMA, ",", KeyEvent.VK_SEMICOLON, ";");

    private KeyNames()
    {
    }

    /**
     * Names a key with those that are held for it.
     *
     * @param key the key
     * @return for example Ctrl+Shift+S
     */
    public static String of(KeyStroke key)
    {
        String name = SIGNS.getOrDefault(key.getKeyCode(), KeyEvent.getKeyText(key.getKeyCode()));
        String held = InputEvent.getModifiersExText(key.getModifiers());
        return held.isEmpty() ? name : held + "+" + name;
    }
}
