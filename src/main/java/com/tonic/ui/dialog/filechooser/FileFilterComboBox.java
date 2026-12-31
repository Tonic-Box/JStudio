package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JComboBox;
import java.awt.Dimension;

/** Offers the files of the kind that is asked for, and all files. */
final class FileFilterComboBox extends JComboBox<ExtensionFileFilter>
{

    private static final long serialVersionUID = 1L;
    private static final int MIN_WIDTH = 180;
    private static final int MAX_WIDTH = 320;

    /**
     * Creates the combo box with the kind that is asked for selected.
     *
     * @param filter the kind
     */
    FileFilterComboBox(ExtensionFileFilter filter)
    {
        addItem(filter);
        if (filter != ExtensionFileFilter.ALL_FILES)
        {
            addItem(ExtensionFileFilter.ALL_FILES);
        }
        setBackground(JStudioTheme.getBgTertiary());
        setForeground(JStudioTheme.getTextPrimary());
        setFont(JStudioTheme.getUIFont(12));
        setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
        setPreferredSize(new Dimension(Math.max(MIN_WIDTH, Math.min(MAX_WIDTH, getPreferredSize().width)), 28));
    }

    /**
     * Gives the kind of files to show.
     *
     * @return the selected one
     */
    ExtensionFileFilter getFilter()
    {
        return getItemAt(getSelectedIndex());
    }
}
