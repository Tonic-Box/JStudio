package com.tonic.ui.core.component;

import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;

/** Tells when the text of a field changes. */
public final class Typing
{

    private Typing()
    {
    }

    /**
     * Does something each time the text of a field changes.
     *
     * @param field the field
     * @param action is run on the event thread
     */
    public static void onTyped(JTextComponent field, Runnable action)
    {
        field.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                action.run();
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
                action.run();
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
            }
        });
    }
}
