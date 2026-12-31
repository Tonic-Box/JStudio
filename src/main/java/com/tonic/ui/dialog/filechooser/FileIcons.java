package com.tonic.ui.dialog.filechooser;

import com.tonic.service.ConsoleLogService;
import com.tonic.ui.core.SwingWorkers;
import lombok.RequiredArgsConstructor;

import javax.swing.Icon;
import javax.swing.JComponent;
import javax.swing.UIManager;
import javax.swing.filechooser.FileSystemView;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The icons the system shows for files. Each is asked for once it is painted, off the event thread, and only once for all files of a kind that look the same. */
@RequiredArgsConstructor
final class FileIcons
{

    private static final Set<String> WITH_OWN_ICON = Set.of(".exe", ".ico", ".lnk", ".url", ".cur", ".ani", ".scr");

    private final JComponent painted;
    private final Map<String, Icon> icons = new HashMap<>();
    private final Set<String> asked = new HashSet<>();
    private final Map<String, File> wanted = new LinkedHashMap<>();
    private boolean loading;

    /**
     * Gives the icon to paint now, and repaints once a better one is known.
     *
     * @param file an existing file or directory
     * @param directory whether it is a directory
     * @return the icon the system shows, or a plain one until that is known
     */
    Icon of(File file, boolean directory)
    {
        String key = key(file, directory);
        Icon icon = icons.get(key);
        if (asked.add(key))
        {
            wanted.put(key, file);
            loadWanted();
        }
        return icon != null ? icon : plain(directory);
    }

    /**
     * Gives the icon for what is not known to exist.
     *
     * @param directory whether it is a directory
     * @return the icon
     */
    static Icon plain(boolean directory)
    {
        return UIManager.getIcon(directory ? "FileView.directoryIcon" : "FileView.fileIcon");
    }

    private static String key(File file, boolean directory)
    {
        int dot = file.getName().lastIndexOf('.');
        String extension = dot < 0 ? "" : file.getName().substring(dot).toLowerCase(Locale.ROOT);
        return directory || WITH_OWN_ICON.contains(extension) ? file.getPath() : extension;
    }

    private void loadWanted()
    {
        if (loading || wanted.isEmpty())
        {
            return;
        }
        loading = true;
        Map<String, File> batch = new LinkedHashMap<>(wanted);
        wanted.clear();
        SwingWorkers.run(() ->
        {
            Map<String, Icon> found = new HashMap<>();
            for (Map.Entry<String, File> entry : batch.entrySet())
            {
                Icon icon = FileSystemView.getFileSystemView().getSystemIcon(entry.getValue());
                if (icon != null)
                {
                    found.put(entry.getKey(), icon);
                }
            }
            return found;
        }, found ->
        {
            icons.putAll(found);
            painted.repaint();
            loaded();
        }, failure ->
        {
            ConsoleLogService.getInstance().error("Icons: " + failure);
            loaded();
        });
    }

    private void loaded()
    {
        loading = false;
        loadWanted();
    }
}
