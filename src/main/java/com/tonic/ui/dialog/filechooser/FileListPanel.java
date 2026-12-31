package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.util.QuickAccessManager;

import javax.swing.BorderFactory;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.table.JTableHeader;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** The file chooser's sortable file table, directories first, with type-ahead search, double-click to open and a context menu for pinning, new folders and deletion. */
final class FileListPanel extends ThemedJPanel
{

    /** Hears what the user does in the list. */
    interface FileListListener
    {
        /**
         * Called when a file or directory is double-clicked or entered.
         *
         * @param entry the file or directory
         */
        void onOpened(FileEntry entry);

        /** Called when several selected files are entered. */
        void onSelectionEntered();

        /** Called when the selection settles. */
        void onSelectionChanged();

        /** Called when the user asks for the directory above. */
        void onUp();

        /** Called when the user asks for a new folder. */
        void onNewFolder();

        /**
         * Called when the user asks to delete files.
         *
         * @param entries the files, never empty
         */
        void onDelete(List<FileEntry> entries);
    }

    private static final long serialVersionUID = 1L;
    private static final int TYPE_AHEAD_TIMEOUT = 1000;
    private static final Comparator<FileEntry> BY_NAME = Comparator.comparing(FileEntry::getName, String.CASE_INSENSITIVE_ORDER);

    private final FileListModel model = new FileListModel();
    private final JTable table = new JTable(model);
    private final transient TableRowSorter<FileListModel> sorter = new TableRowSorter<>(model);
    private final transient FileListListener listener;
    private final boolean editable;

    private final StringBuilder typeAhead = new StringBuilder();
    private long lastTyped;

    /**
     * Creates an empty list.
     *
     * @param several whether several files can be selected
     * @param editable whether folders can be made and files deleted
     * @param listener told what the user does
     */
    FileListPanel(boolean several, boolean editable, FileListListener listener)
    {
        super(BackgroundStyle.TERTIARY, new BorderLayout());
        this.listener = listener;
        this.editable = editable;

        table.setSelectionMode(several ? ListSelectionModel.MULTIPLE_INTERVAL_SELECTION : ListSelectionModel.SINGLE_SELECTION);
        setUpTable();
        setUpSorting();
        setUpInput();

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(null);
        scrollPane.getViewport().setBackground(JStudioTheme.getBgTertiary());
        add(scrollPane, BorderLayout.CENTER);
    }

    private void setUpTable()
    {
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 0));
        table.setRowHeight(UIConstants.TABLE_ROW_HEIGHT + 4);
        table.setBackground(JStudioTheme.getBgTertiary());
        table.setForeground(JStudioTheme.getTextPrimary());
        table.setSelectionBackground(JStudioTheme.getSelection());
        table.setSelectionForeground(JStudioTheme.getTextPrimary());
        table.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_NORMAL));
        table.setFillsViewportHeight(true);

        FileListRenderer renderer = new FileListRenderer(new FileIcons(table));
        int[] widths = {28, 200, 80, 130, 100};
        for (int i = 0; i < widths.length; i++)
        {
            TableColumn column = table.getColumnModel().getColumn(i);
            column.setCellRenderer(renderer);
            column.setPreferredWidth(widths[i]);
        }
        table.getColumnModel().getColumn(FileListModel.COL_ICON).setMinWidth(widths[0]);
        table.getColumnModel().getColumn(FileListModel.COL_ICON).setMaxWidth(widths[0]);

        JTableHeader header = table.getTableHeader();
        header.setBackground(JStudioTheme.getBgSecondary());
        header.setForeground(JStudioTheme.getTextPrimary());
        header.setFont(JStudioTheme.getUIFont(11));
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));
        header.setReorderingAllowed(false);
    }

    private void setUpSorting()
    {
        sorter.setSortable(FileListModel.COL_ICON, false);
        sorter.setComparator(FileListModel.COL_NAME, directoriesFirst(BY_NAME));
        sorter.setComparator(FileListModel.COL_SIZE, directoriesFirst(Comparator.comparingLong(FileEntry::getSize)));
        sorter.setComparator(FileListModel.COL_DATE, directoriesFirst(Comparator.comparingLong(FileEntry::getModified)));
        sorter.setComparator(FileListModel.COL_TYPE, directoriesFirst(Comparator.comparing(FileEntry::getType, String.CASE_INSENSITIVE_ORDER)));
        sorter.setMaxSortKeys(1);
        sorter.setSortKeys(List.of(new RowSorter.SortKey(FileListModel.COL_NAME, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);
    }

    private Comparator<FileEntry> directoriesFirst(Comparator<FileEntry> order)
    {
        Comparator<FileEntry> full = order.thenComparing(BY_NAME);
        return (a, b) ->
        {
            if (a.isDirectory() == b.isDirectory())
            {
                return full.compare(a, b);
            }
            boolean descending = sorter.getSortKeys().get(0).getSortOrder() == SortOrder.DESCENDING;
            return a.isDirectory() == descending ? 1 : -1;
        };
    }

    private void setUpInput()
    {
        table.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                int row = table.rowAtPoint(e.getPoint());
                if (e.getClickCount() == 2 && e.getButton() == MouseEvent.BUTTON1 && row >= 0)
                {
                    listener.onOpened(entryAt(row));
                }
            }

            @Override
            public void mousePressed(MouseEvent e)
            {
                maybeShowMenu(e);
            }

            @Override
            public void mouseReleased(MouseEvent e)
            {
                maybeShowMenu(e);
            }
        });
        table.addKeyListener(new KeyAdapter()
        {
            @Override
            public void keyPressed(KeyEvent e)
            {
                handleKey(e);
            }

            @Override
            public void keyTyped(KeyEvent e)
            {
                if (!Character.isISOControl(e.getKeyChar()) && !e.isControlDown() && !e.isAltDown())
                {
                    typeAhead(e.getKeyChar());
                }
            }
        });
        table.getSelectionModel().addListSelectionListener(e ->
        {
            if (!e.getValueIsAdjusting())
            {
                listener.onSelectionChanged();
            }
        });
    }

    private void maybeShowMenu(MouseEvent e)
    {
        if (!e.isPopupTrigger())
        {
            return;
        }
        int row = table.rowAtPoint(e.getPoint());
        if (row < 0)
        {
            table.clearSelection();
        }
        else if (!table.isRowSelected(row))
        {
            table.setRowSelectionInterval(row, row);
        }

        JPopupMenu menu = createMenu();
        if (menu.getComponentCount() > 0)
        {
            menu.show(table, e.getX(), e.getY());
        }
    }

    private JPopupMenu createMenu()
    {
        JPopupMenu menu = new JPopupMenu();
        List<FileEntry> selected = getSelected();
        if (selected.size() == 1 && selected.get(0).isDirectory())
        {
            QuickAccessManager manager = QuickAccessManager.getInstance();
            FileEntry directory = selected.get(0);
            boolean pinned = manager.isPinned(directory.getFile());
            menu.add(pinned ? "Unpin from Quick Access" : "Pin to Quick Access").addActionListener(e ->
            {
                if (pinned)
                {
                    manager.removePinned(directory.getFile());
                }
                else
                {
                    manager.addPinned(directory.getFile());
                }
            });
        }
        if (editable)
        {
            if (menu.getComponentCount() > 0)
            {
                menu.addSeparator();
            }
            menu.add("New Folder").addActionListener(e -> listener.onNewFolder());
            if (!selected.isEmpty())
            {
                menu.addSeparator();
                menu.add("Delete").addActionListener(e -> listener.onDelete(selected));
            }
        }
        return menu;
    }

    private void handleKey(KeyEvent e)
    {
        List<FileEntry> selected = getSelected();
        switch (e.getKeyCode())
        {
            case KeyEvent.VK_ENTER:
                if (selected.size() == 1)
                {
                    listener.onOpened(selected.get(0));
                }
                else if (!selected.isEmpty())
                {
                    listener.onSelectionEntered();
                }
                break;
            case KeyEvent.VK_BACK_SPACE:
                listener.onUp();
                break;
            case KeyEvent.VK_HOME:
                selectRow(0);
                break;
            case KeyEvent.VK_END:
                selectRow(table.getRowCount() - 1);
                break;
            case KeyEvent.VK_DELETE:
                if (editable && !selected.isEmpty())
                {
                    listener.onDelete(selected);
                }
                break;
            default:
                return;
        }
        e.consume();
    }

    private void typeAhead(char typed)
    {
        long now = System.currentTimeMillis();
        if (now - lastTyped > TYPE_AHEAD_TIMEOUT)
        {
            typeAhead.setLength(0);
        }
        lastTyped = now;
        typeAhead.append(typed);
        String prefix = typeAhead.toString();
        for (int row = 0; row < table.getRowCount(); row++)
        {
            if (entryAt(row).getName().regionMatches(true, 0, prefix, 0, prefix.length()))
            {
                selectRow(row);
                return;
            }
        }
    }

    private void selectRow(int row)
    {
        if (row >= 0 && row < table.getRowCount())
        {
            table.setRowSelectionInterval(row, row);
            table.scrollRectToVisible(table.getCellRect(row, 0, true));
        }
    }

    private FileEntry entryAt(int row)
    {
        return model.getEntry(table.convertRowIndexToModel(row));
    }

    /**
     * Replaces the files, with none selected and the first in view.
     *
     * @param entries the files, in any order
     */
    void setEntries(List<FileEntry> entries)
    {
        model.setEntries(entries);
        table.scrollRectToVisible(table.getCellRect(0, 0, true));
    }

    /**
     * Lists the selected files.
     *
     * @return the files as they are ordered on screen, empty if none is selected
     */
    List<FileEntry> getSelected()
    {
        return Arrays.stream(table.getSelectedRows()).mapToObj(this::entryAt).collect(Collectors.toUnmodifiableList());
    }

    /**
     * Selects a file and scrolls to it, if it is listed.
     *
     * @param name the file name, in any case
     */
    void select(String name)
    {
        for (int row = 0; row < table.getRowCount(); row++)
        {
            if (entryAt(row).getName().equalsIgnoreCase(name))
            {
                selectRow(row);
                return;
            }
        }
    }

    /** Focuses the table. */
    void focusTable()
    {
        table.requestFocusInWindow();
    }
}
