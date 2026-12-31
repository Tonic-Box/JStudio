package com.tonic.ui.dialog.filechooser;

/** What a file chooser asks for. */
public enum FileChooserMode
{
    /** Existing files. */
    OPEN_FILE,

    /** Existing files or directories. */
    OPEN_FILE_OR_DIRECTORY,

    /** The name and place of a file to write. */
    SAVE_FILE,

    /** An existing directory. */
    SELECT_DIRECTORY
}
