package com.tonic.ui.dialog.filechooser;

import com.tonic.service.ConsoleLogService;
import com.tonic.ui.core.SwingWorkers;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.util.QuickAccessManager;
import lombok.RequiredArgsConstructor;

import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** The file chooser's sidebar of pinned, special, recent and drive locations, kept in sync with QuickAccessManager. A pin that is not found stays, dimmed, and any other location is left out. */
final class QuickAccessPanel extends ThemedJPanel implements QuickAccessManager.QuickAccessListener
{

    private static final long serialVersionUID = 1L;
    private static final File HOME = new File(System.getProperty("user.home"));

    private final transient Consumer<File> picked;
    private final transient QuickAccessManager manager = QuickAccessManager.getInstance();
    private final transient FileIcons icons = new FileIcons(this);
    private final Map<File, Boolean> found = new HashMap<>();
    private final Map<File, String> driveNames = new HashMap<>();

    private final Section pinned = new Section("Pinned", this::fillPinnedMenu);
    private final Section special = new Section("Quick Access", this::fillMenu);
    private final Section recent = new Section("Recent", this::fillRecentMenu);
    private final Section drives = new Section("This PC", this::fillMenu);

    /**
     * Creates the sidebar, which fills once it is shown.
     *
     * @param picked told when a location is picked
     */
    QuickAccessPanel(Consumer<File> picked)
    {
        super(BackgroundStyle.SECONDARY, new BorderLayout());
        this.picked = picked;

        setPreferredSize(new Dimension(170, 0));
        setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, JStudioTheme.getBorder()));

        JPanel sections = new JPanel();
        sections.setLayout(new BoxLayout(sections, BoxLayout.Y_AXIS));
        sections.setBackground(JStudioTheme.getBgSecondary());
        sections.add(pinned);
        sections.add(special);
        sections.add(recent);
        sections.add(drives);

        JPanel top = new ThemedJPanel(BackgroundStyle.SECONDARY, new BorderLayout());
        top.add(sections, BorderLayout.NORTH);
        JScrollPane scrollPane = new JScrollPane(top);
        scrollPane.setBorder(null);
        scrollPane.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollPane.getVerticalScrollBar().setUnitIncrement(UIConstants.TABLE_ROW_HEIGHT);
        add(scrollPane, BorderLayout.CENTER);
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        manager.addListener(this);
        special.show(List.of(new File(HOME, "Desktop"), new File(HOME, "Documents"), new File(HOME, "Downloads"), HOME));
        drives.show(Arrays.asList(File.listRoots()));
        onPinnedChanged(manager.getPinnedDirectories());
        onRecentChanged(manager.getRecentDirectories());
    }

    @Override
    public void removeNotify()
    {
        manager.removeListener(this);
        super.removeNotify();
    }

    @Override
    public void onPinnedChanged(List<File> directories)
    {
        pinned.show(directories);
    }

    @Override
    public void onRecentChanged(List<File> directories)
    {
        recent.show(directories);
    }

    private void look(File directory)
    {
        SwingWorkers.run(directory::isDirectory, exists ->
        {
            found.put(directory, exists);
            special.update();
            recent.update();
            pinned.update();
        }, this::log);
    }

    private void lookUpName(File drive)
    {
        SwingWorkers.run(() -> FileSystemWorker.displayName(drive), name ->
        {
            driveNames.put(drive, name);
            drives.update();
        }, this::log);
    }

    private void log(Throwable failure)
    {
        ConsoleLogService.getInstance().error("Quick access: " + failure);
    }

    private void fillPinnedMenu(JPopupMenu menu, File directory)
    {
        menu.add("Unpin").addActionListener(e -> manager.removePinned(directory));
        menu.addSeparator();
        menu.add("Move Up").addActionListener(e -> manager.movePinnedUp(directory));
        menu.add("Move Down").addActionListener(e -> manager.movePinnedDown(directory));
    }

    private void fillRecentMenu(JPopupMenu menu, File directory)
    {
        if (!manager.isPinned(directory))
        {
            menu.add("Pin to Quick Access").addActionListener(e -> manager.addPinned(directory));
        }
        menu.add("Remove").addActionListener(e -> manager.removeRecent(directory));
        menu.addSeparator();
        menu.add("Clear All Recent").addActionListener(e -> manager.clearRecent());
    }

    private void fillMenu(JPopupMenu menu, File directory)
    {
        if (manager.isPinned(directory))
        {
            menu.add("Unpin").addActionListener(e -> manager.removePinned(directory));
        }
        else
        {
            menu.add("Pin to Quick Access").addActionListener(e -> manager.addPinned(directory));
        }
    }

    /** Adds what can be done with a location to its menu. */
    @FunctionalInterface
    private interface MenuFiller
    {
        void fill(JPopupMenu menu, File directory);
    }

    /** One group of locations under a heading, hidden while it is empty. */
    private final class Section extends JPanel
    {

        private static final long serialVersionUID = 1L;
        private final DefaultListModel<File> model = new DefaultListModel<>();
        private final JList<File> list = new JList<>(model);
        private final transient MenuFiller menuFiller;
        private transient List<File> directories = List.of();

        private Section(String title, MenuFiller menuFiller)
        {
            super(new BorderLayout());
            this.menuFiller = menuFiller;
            setOpaque(false);
            setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
            setAlignmentX(Component.LEFT_ALIGNMENT);

            JLabel header = new JLabel(title);
            header.setForeground(JStudioTheme.getTextSecondary());
            header.setFont(JStudioTheme.getUIFont(11).deriveFont(Font.BOLD));
            header.setBorder(BorderFactory.createEmptyBorder(8, 12, 4, 8));
            add(header, BorderLayout.NORTH);

            list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
            list.setBackground(JStudioTheme.getBgSecondary());
            list.setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_NORMAL));
            list.setFixedCellHeight(UIConstants.TABLE_ROW_HEIGHT + 6);
            list.setCellRenderer(new LocationRenderer(this));
            list.addMouseListener(new MouseAdapter()
            {
                @Override
                public void mouseClicked(MouseEvent e)
                {
                    File directory = at(e);
                    if (directory != null && e.getClickCount() == 1 && SwingUtilities.isLeftMouseButton(e))
                    {
                        list.clearSelection();
                        picked.accept(directory);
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
            add(list, BorderLayout.CENTER);
        }

        private File at(MouseEvent e)
        {
            int index = list.locationToIndex(e.getPoint());
            Rectangle cell = index < 0 ? null : list.getCellBounds(index, index);
            return cell != null && cell.contains(e.getPoint()) ? model.get(index) : null;
        }

        private void maybeShowMenu(MouseEvent e)
        {
            File directory = at(e);
            if (directory != null && e.isPopupTrigger())
            {
                list.setSelectedValue(directory, false);
                JPopupMenu menu = new JPopupMenu();
                menuFiller.fill(menu, directory);
                menu.show(list, e.getX(), e.getY());
            }
        }

        private void show(List<File> shown)
        {
            directories = shown;
            update();
            for (File directory : shown)
            {
                if (this == drives || directory.getParentFile() == null)
                {
                    lookUpName(directory);
                }
                if (this != drives && !found.containsKey(directory))
                {
                    look(directory);
                }
            }
        }

        private void update()
        {
            List<File> shown = directories.stream().filter(directory -> this == pinned || this == drives || found.getOrDefault(directory, false)).collect(Collectors.toList());
            if (!shown.equals(Arrays.asList(model.toArray())))
            {
                model.clear();
                shown.forEach(model::addElement);
            }
            setVisible(!shown.isEmpty());
            list.repaint();
        }

        private String nameOf(File directory)
        {
            if (this == special && directory.equals(HOME))
            {
                return "Home";
            }
            return directory.getParentFile() == null ? driveNames.getOrDefault(directory, directory.getPath()) : directory.getName();
        }

        private boolean isMissing(File directory)
        {
            return this == pinned && !found.getOrDefault(directory, true);
        }

        private Icon iconOf(File directory)
        {
            boolean known = this == drives ? driveNames.containsKey(directory) : found.getOrDefault(directory, false);
            return known ? icons.of(directory, true) : FileIcons.plain(true);
        }
    }

    /** Shows a location with its icon and name, and its path as the tool tip. */
    @RequiredArgsConstructor
    private final class LocationRenderer extends DefaultListCellRenderer
    {

        private static final long serialVersionUID = 1L;
        private final Section section;

        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus)
        {
            File directory = (File) value;
            boolean missing = section.isMissing(directory);
            super.getListCellRendererComponent(list, section.nameOf(directory), index, isSelected, false);
            setIcon(section.iconOf(directory));
            setIconTextGap(4);
            setToolTipText(directory.getPath() + (missing ? " (not found)" : ""));
            setForeground(missing ? JStudioTheme.getTextDisabled() : JStudioTheme.getTextPrimary());
            setBackground(isSelected ? JStudioTheme.getSelection() : JStudioTheme.getBgSecondary());
            setBorder(BorderFactory.createEmptyBorder(3, 12, 3, 8));
            return this;
        }
    }
}
