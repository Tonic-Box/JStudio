package com.tonic.ui.core.component;

import lombok.Getter;

import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.plaf.basic.BasicComboBoxEditor;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/** An editable combo box whose list narrows to items containing the typed text, ignoring case; Escape restores the last selection. */
public class FilterableComboBox<T> extends JComboBox<T>
{

    private final Function<T, String> textExtractor;
    private final JTextField field;
    private List<T> allItems = List.of();
    @Getter
    private T chosen;
    @Getter
    private boolean filtering;
    private boolean selecting;

    /**
     * Creates an empty combo box.
     *
     * @param textExtractor gives the text an item is shown and matched by
     */
    public FilterableComboBox(Function<T, String> textExtractor)
    {
        super(new DefaultComboBoxModel<>());
        this.textExtractor = textExtractor;
        ItemEditor editor = new ItemEditor();
        field = (JTextField) editor.getEditorComponent();
        setEditor(editor);
        setEditable(true);
        listenToField();
    }

    /**
     * Replaces the full item list and selects the first item, or clears the editor if the list is empty.
     *
     * @param items the items; copied
     */
    public void setAllItems(List<T> items)
    {
        allItems = List.copyOf(items);
        chosen = allItems.isEmpty() ? null : allItems.get(0);
        showAll();
    }

    private void listenToField()
    {
        field.addFocusListener(new FocusAdapter()
        {
            @Override
            public void focusLost(FocusEvent e)
            {
                showAll();
            }
        });
        Typing.onTyped(field, this::filter);
        field.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                if (e.getKeyCode() == KeyEvent.VK_ESCAPE)
                {
                    hidePopup();
                    showAll();
                }
                else if (e.getKeyCode() == KeyEvent.VK_ENTER && findItem(getSelectedItem()) != null)
                {
                    hidePopup();
                    chosen = findItem(getSelectedItem());
                    field.setText(textExtractor.apply(chosen));
                }
                else if (e.getKeyCode() == KeyEvent.VK_DOWN && !isPopupVisible() && getItemCount() > 0)
                {
                    showPopup();
                }
            }
        });
    }

    private void showAll()
    {
        filtering = true;
        try
        {
            narrowTo("");
            setSelectedItem(chosen);
            field.setText(chosen == null ? "" : textExtractor.apply(chosen));
        }
        finally
        {
            filtering = false;
        }
    }

    private void filter()
    {
        if (!filtering && !selecting && field.isFocusOwner())
        {
            SwingUtilities.invokeLater(this::showMatches);
        }
    }

    private void showMatches()
    {
        filtering = true;
        try
        {
            String text = field.getText();
            int caret = field.getCaretPosition();
            narrowTo(text);
            field.setText(text);
            field.setCaretPosition(Math.min(caret, text.length()));
            if (!text.isEmpty() && getItemCount() > 0 && isShowing())
            {
                showPopup();
            }
        }
        finally
        {
            filtering = false;
        }
    }

    private void narrowTo(String text)
    {
        String wanted = text.toLowerCase(Locale.ROOT);
        DefaultComboBoxModel<T> model = (DefaultComboBoxModel<T>) getModel();
        model.removeAllElements();
        allItems.stream().filter(item -> textExtractor.apply(item).toLowerCase(Locale.ROOT).contains(wanted)).forEach(model::addElement);
    }

    private T findItem(Object candidate)
    {
        return allItems.stream().filter(item -> item.equals(candidate)).findFirst().orElse(null);
    }

    @Override
    public void setSelectedItem(Object item)
    {
        selecting = true;
        try
        {
            T match = findItem(item);
            chosen = match != null ? match : chosen;
            super.setSelectedItem(item);
        }
        finally
        {
            selecting = false;
        }
    }

    private final class ItemEditor extends BasicComboBoxEditor
    {
        @Override
        public void setItem(Object item)
        {
            T known = findItem(item);
            super.setItem(known == null ? item : textExtractor.apply(known));
        }

        @Override
        public Object getItem()
        {
            String text = editor.getText();
            return chosen != null && textExtractor.apply(chosen).equals(text) ? chosen : allItems.stream().filter(item -> textExtractor.apply(item).equals(text)).findFirst().orElse(chosen);
        }
    }
}
