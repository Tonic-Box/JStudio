package com.tonic.ui.dialog.filechooser;

import lombok.AccessLevel;
import lombok.Getter;

import java.io.File;

/** What a file chooser is opened for. */
@Getter(AccessLevel.PACKAGE)
public final class FileChooserRequest
{

    private final FileChooserMode mode;
    private final String title;
    private File start;
    private String fileName = "";
    private boolean several;
    private ExtensionFileFilter filter = ExtensionFileFilter.ALL_FILES;

    /**
     * Creates a request for one file or directory.
     *
     * @param mode what is asked for
     * @param title the dialog title
     */
    public FileChooserRequest(FileChooserMode mode, String title)
    {
        this.mode = mode;
        this.title = title;
    }

    /**
     * Starts in a directory instead of the one used last.
     *
     * @param directory the directory, or null for the one used last
     * @return this request
     */
    public FileChooserRequest startIn(File directory)
    {
        start = directory;
        return this;
    }

    /**
     * Suggests a file name.
     *
     * @param name the name
     * @return this request
     */
    public FileChooserRequest named(String name)
    {
        fileName = name;
        return this;
    }

    /**
     * Lets more than one file be chosen.
     *
     * @return this request
     */
    public FileChooserRequest several()
    {
        several = true;
        return this;
    }

    /**
     * Shows only files of one kind until the user asks for all. A new file that has none of the extensions is given the first.
     *
     * @param kind what the files are called, or null for files of any kind
     * @param extensions their extensions, without dots
     * @return this request
     */
    public FileChooserRequest ofKind(String kind, String... extensions)
    {
        filter = kind == null ? ExtensionFileFilter.ALL_FILES : new ExtensionFileFilter(kind, extensions);
        return this;
    }
}
