package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.core.component.Load;

import javax.swing.filechooser.FileSystemView;
import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads directories for the file chooser. All of it can wait for a disk or a network, so it must run off the event thread. */
final class FileSystemWorker
{

    private FileSystemWorker()
    {
    }

    /**
     * Reads a directory in one pass, leaving out what cannot be read in it.
     *
     * @param directory the directory
     * @param load tells whether the result is still wanted
     * @return what is in it
     * @throws IOException if it is no directory or cannot be opened
     */
    static Folder read(File directory, Load load) throws IOException
    {
        Path root = directory.toPath().toAbsolutePath().normalize();
        List<FileEntry> entries = new ArrayList<>();
        Files.walkFileTree(root, EnumSet.of(FileVisitOption.FOLLOW_LINKS), 1, new SimpleFileVisitor<>()
        {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException
            {
                if (file.equals(root))
                {
                    throw new NotDirectoryException(root.toString());
                }
                entries.add(new FileEntry(file.toFile(), attributes));
                return load.isCancelled() ? FileVisitResult.TERMINATE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException failure) throws IOException
            {
                if (file.equals(root))
                {
                    throw failure;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        return new Folder(root.toFile(), pathTo(root), entries);
    }

    private static Map<File, String> pathTo(Path directory)
    {
        Map<File, String> path = new LinkedHashMap<>();
        path.put(directory.getRoot().toFile(), displayName(directory.getRoot().toFile()));
        for (int count = 1; count <= directory.getNameCount(); count++)
        {
            File step = directory.getRoot().resolve(directory.subpath(0, count)).toFile();
            path.put(step, displayName(step));
        }
        return path;
    }

    /**
     * Finds the name the system shows for a directory.
     *
     * @param directory the directory
     * @return the name, or its path when it has none
     */
    static String displayName(File directory)
    {
        String shown = FileSystemView.getFileSystemView().getSystemDisplayName(directory);
        String name = shown == null || shown.isEmpty() ? directory.getName() : shown;
        return name.isEmpty() ? directory.getPath() : name;
    }

    /**
     * Finds the nearest directory that exists.
     *
     * @param directory where to start
     * @return the directory, or the one it is in and so on, or the home directory when none of them exists
     */
    static File nearestExisting(File directory)
    {
        for (File candidate = directory.getAbsoluteFile(); candidate != null; candidate = candidate.getParentFile())
        {
            if (candidate.isDirectory())
            {
                return candidate;
            }
        }
        return new File(System.getProperty("user.home"));
    }
}
