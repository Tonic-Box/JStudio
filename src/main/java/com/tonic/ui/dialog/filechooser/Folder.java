package com.tonic.ui.dialog.filechooser;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.io.File;
import java.util.List;
import java.util.Map;

/** A directory as it was when it was read. */
@Getter(AccessLevel.PACKAGE)
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
final class Folder
{

    private final File directory;
    /** The directories from the root to this one, with the names they are shown by. */
    private final Map<File, String> path;
    private final List<FileEntry> entries;
}
