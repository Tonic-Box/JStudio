package com.tonic.ui.file;

import com.tonic.ui.dialog.filechooser.FileChooserDialog;
import com.tonic.ui.dialog.filechooser.FileChooserMode;
import com.tonic.ui.dialog.filechooser.FileChooserRequest;

import java.awt.Component;
import java.io.File;
import java.util.List;

/** The dialogs for choosing files to open and save, which start where the last one ended. */
public final class FileDialogs
{

    private FileDialogs()
    {
    }

    /**
     * Asks for one existing file.
     *
     * @param parent the component to show the dialog over
     * @param title the dialog title
     * @param kind what the files are called, or null for files of any kind
     * @param extensions the extensions offered, without dots
     * @return the file, or null when none was chosen
     */
    public static File open(Component parent, String title, String kind, String... extensions)
    {
        return askForOne(parent, new FileChooserRequest(FileChooserMode.OPEN_FILE, title).ofKind(kind, extensions));
    }

    /**
     * Asks for existing files, directories or both.
     *
     * @param parent the component to show the dialog over
     * @param title the dialog title
     * @param withDirectories whether directories can be chosen
     * @param kind what the files are called, or null for files of any kind
     * @param extensions the extensions offered, without dots
     * @return the chosen files, empty when none was chosen
     */
    public static List<File> openSeveral(Component parent, String title, boolean withDirectories, String kind, String... extensions)
    {
        FileChooserMode mode = withDirectories ? FileChooserMode.OPEN_FILE_OR_DIRECTORY : FileChooserMode.OPEN_FILE;
        return FileChooserDialog.ask(parent, new FileChooserRequest(mode, title).several().ofKind(kind, extensions));
    }

    /**
     * Asks for an existing directory.
     *
     * @param parent the component to show the dialog over
     * @param title the dialog title
     * @param start the directory to start in, or null for the one used last
     * @return the directory, or null when none was chosen
     */
    public static File directory(Component parent, String title, File start)
    {
        return askForOne(parent, new FileChooserRequest(FileChooserMode.SELECT_DIRECTORY, title).startIn(start));
    }

    /**
     * Asks where to save a file, and again before one that exists is replaced. A new file whose name ends with none of the extensions offered is given the first one.
     *
     * @param parent the component to show the dialog over
     * @param title the dialog title
     * @param name the suggested file name
     * @param kind what such files are called
     * @param extensions the extensions offered, without dots
     * @return the file, or null when none was chosen
     */
    public static File save(Component parent, String title, String name, String kind, String... extensions)
    {
        return askForOne(parent, new FileChooserRequest(FileChooserMode.SAVE_FILE, title).named(name).ofKind(kind, extensions));
    }

    private static File askForOne(Component parent, FileChooserRequest request)
    {
        List<File> chosen = FileChooserDialog.ask(parent, request);
        return chosen.isEmpty() ? null : chosen.get(0);
    }
}
