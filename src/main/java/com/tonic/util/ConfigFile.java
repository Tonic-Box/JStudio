package com.tonic.util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** UTF-8 file access under ~/.jstudio that replaces a file only once its new contents are complete. */
public final class ConfigFile
{

    private ConfigFile()
    {
    }

    /**
     * Writes a file beside the target and moves it over the target, ignoring any failure.
     *
     * @param file the file to replace
     * @param contents the text to store
     */
    public static void write(Path file, String contents)
    {
        try
        {
            SafeFiles.write(file, out -> out.write(contents.getBytes(StandardCharsets.UTF_8)));
        }
        catch (IOException ignored)
        {
        }
    }

    /**
     * Reads a whole file.
     *
     * @param file the file to read
     * @return its contents, or an empty string where there is no file or it cannot be read
     */
    public static String read(Path file)
    {
        try
        {
            return Files.isRegularFile(file)
                    ? Files.readString(file)
                    : "";
        }
        catch (IOException unreadable)
        {
            return "";
        }
    }
}
