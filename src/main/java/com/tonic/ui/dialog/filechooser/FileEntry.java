package com.tonic.ui.dialog.filechooser;

import lombok.AccessLevel;
import lombok.Getter;

import java.io.File;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;

/** A file or directory as it was when its directory was read. */
@Getter(AccessLevel.PACKAGE)
final class FileEntry
{

    private static final Map<String, String> TYPES = Map.of("JAR", "JAR Archive", "CLASS", "Class File", "JAVA", "Java Source", "TXT", "Text File", "MD", "Markdown", "PROPERTIES", "Properties");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm").withZone(ZoneId.systemDefault());

    private final File file;
    private final String name;
    private final boolean directory;
    private final long size;
    private final long modified;
    private final String type;

    FileEntry(File file, BasicFileAttributes attributes)
    {
        this.file = file;
        name = file.getName();
        directory = attributes.isDirectory();
        size = directory ? -1 : attributes.size();
        modified = attributes.lastModifiedTime().toMillis();
        type = directory ? "Folder" : typeOf(name);
    }

    private static String typeOf(String name)
    {
        int dot = name.lastIndexOf('.');
        if (dot <= 0 || dot == name.length() - 1)
        {
            return "File";
        }
        String extension = name.substring(dot + 1).toUpperCase(Locale.ROOT);
        return TYPES.getOrDefault(extension, extension + " File");
    }

    /**
     * Words the size.
     *
     * @return the size in B, KB, MB or GB, or -- for a directory
     */
    String getFormattedSize()
    {
        if (directory)
        {
            return "--";
        }
        if (size < 1024)
        {
            return size + " B";
        }
        int unit = size < 1 << 20 ? 1 : size < 1 << 30 ? 2 : 3;
        return String.format("%.1f %cB", size / Math.pow(1024, unit), " KMG".charAt(unit));
    }

    /**
     * Words the time of the last change.
     *
     * @return the time in the form Jan 05, 2026 14:30
     */
    String getFormattedDate()
    {
        return DATE.format(Instant.ofEpochMilli(modified));
    }

    @Override
    public String toString()
    {
        return name;
    }
}
