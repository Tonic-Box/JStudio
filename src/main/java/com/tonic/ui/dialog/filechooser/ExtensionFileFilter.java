package com.tonic.ui.dialog.filechooser;

import lombok.Getter;

import java.util.List;
import java.util.Locale;

/** Files of one kind, told by their extension whatever its case. */
final class ExtensionFileFilter
{

    /** Accepts every file. */
    static final ExtensionFileFilter ALL_FILES = new ExtensionFileFilter("All Files");

    private final String kind;
    /** The accepted extensions without dots, empty when every file is accepted. */
    @Getter
    private final List<String> extensions;

    ExtensionFileFilter(String kind, String... extensions)
    {
        this.kind = kind;
        this.extensions = List.of(extensions);
    }

    /**
     * Tells whether a file is of this kind.
     *
     * @param name the file name
     * @return true if it has one of the extensions, or if every file is accepted
     */
    boolean accepts(String name)
    {
        String lower = name.toLowerCase(Locale.ROOT);
        return extensions.isEmpty() || extensions.stream().anyMatch(extension -> lower.endsWith('.' + extension.toLowerCase(Locale.ROOT)));
    }

    @Override
    public String toString()
    {
        return kind + " (*." + (extensions.isEmpty() ? "*" : String.join(", *.", extensions)) + ")";
    }
}
