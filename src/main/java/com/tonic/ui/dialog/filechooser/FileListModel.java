package com.tonic.ui.dialog.filechooser;

import javax.swing.table.AbstractTableModel;
import java.util.List;

/** The files of a directory. Every column of a row holds the file itself, and the renderer shows the part of it that the column is for. */
final class FileListModel extends AbstractTableModel
{

    static final int COL_ICON = 0;
    static final int COL_NAME = 1;
    static final int COL_SIZE = 2;
    static final int COL_DATE = 3;
    static final int COL_TYPE = 4;

    private static final long serialVersionUID = 1L;
    private static final List<String> COLUMN_NAMES = List.of("", "Name", "Size", "Date Modified", "Type");

    private transient List<FileEntry> entries = List.of();

    @Override
    public int getRowCount()
    {
        return entries.size();
    }

    @Override
    public int getColumnCount()
    {
        return COLUMN_NAMES.size();
    }

    @Override
    public String getColumnName(int column)
    {
        return COLUMN_NAMES.get(column);
    }

    @Override
    public Object getValueAt(int row, int column)
    {
        return entries.get(row);
    }

    /**
     * Gives the file in a row.
     *
     * @param row the row of this model
     * @return the file
     */
    FileEntry getEntry(int row)
    {
        return entries.get(row);
    }

    /**
     * Replaces the rows.
     *
     * @param files the files, in any order
     */
    void setEntries(List<FileEntry> files)
    {
        entries = files;
        fireTableDataChanged();
    }
}
