package com.tonic.service.run;

import com.tonic.util.SafeFiles;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** A folder that receives one file for each class, laid out by package. Several threads may write to it. */
final class ExportFolder
{

    private final Path folder;
    private final Set<String> taken = ConcurrentHashMap.newKeySet();

    /**
     * Prepares to write to a folder.
     *
     * @param folder the folder, created if missing
     */
    ExportFolder(File folder)
    {
        this.folder = folder.toPath().toAbsolutePath().normalize();
    }

    /**
     * Writes the file of a class.
     *
     * @param className the internal name of the class
     * @param extension what the file name ends with, with its dot
     * @param data what is in the file
     * @throws IOException if the file cannot be written or the name of the class leads out of the folder
     */
    void write(String className, String extension, byte[] data) throws IOException
    {
        Path file = folder.resolve(className + extension).normalize();
        if (!file.startsWith(folder))
        {
            throw new IOException("its name leads out of the folder");
        }
        if (!taken.add(className.toLowerCase(Locale.ROOT)))
        {
            throw new IOException("another class has the same name in other upper and lower case letters; only an archive can hold both");
        }
        SafeFiles.write(file, out -> out.write(data));
    }
}
