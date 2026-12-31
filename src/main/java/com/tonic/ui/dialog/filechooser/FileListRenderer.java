package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.theme.JStudioTheme;
import lombok.RequiredArgsConstructor;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.Component;

/** Shows a file in the file list, with striped rows and muted text for types and directory sizes. */
@RequiredArgsConstructor
final class FileListRenderer extends DefaultTableCellRenderer
{

    private static final long serialVersionUID = 1L;

    private final transient FileIcons icons;

    @Override
    public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column)
    {
        FileEntry entry = (FileEntry) value;
        int shown = table.convertColumnIndexToModel(column);
        super.getTableCellRendererComponent(table, textOf(entry, shown), isSelected, false, row, column);

        boolean muted = !isSelected && (shown == FileListModel.COL_TYPE || shown == FileListModel.COL_SIZE && entry.isDirectory());
        setForeground(muted ? JStudioTheme.getTextSecondary() : JStudioTheme.getTextPrimary());
        setBackground(isSelected ? JStudioTheme.getSelection() : row % 2 == 0 ? JStudioTheme.getBgTertiary() : JStudioTheme.getBgSecondary());
        setIcon(shown == FileListModel.COL_ICON ? icons.of(entry.getFile(), entry.isDirectory()) : null);
        setHorizontalAlignment(shown == FileListModel.COL_ICON ? JLabel.CENTER : shown == FileListModel.COL_SIZE ? JLabel.RIGHT : JLabel.LEFT);
        setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        return this;
    }

    private static String textOf(FileEntry entry, int column)
    {
        switch (column)
        {
            case FileListModel.COL_NAME:
                return entry.getName();
            case FileListModel.COL_SIZE:
                return entry.getFormattedSize();
            case FileListModel.COL_DATE:
                return entry.getFormattedDate();
            case FileListModel.COL_TYPE:
                return entry.getType();
            default:
                return "";
        }
    }
}
