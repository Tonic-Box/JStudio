package com.tonic.util;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** File writing that leaves an existing file as it was until its replacement is complete. */
public final class SafeFiles
{

    private SafeFiles()
    {
    }

    /**
     * Writes a file beside the target and moves it over the target, creating missing parent directories. A link is followed to the file it stands for.
     *
     * @param file the file to create or replace
     * @param contents writes the new contents
     * @throws IOException if writing fails, in which case the target is unchanged
     */
    public static void write(Path file, Contents contents) throws IOException
    {
        Path target = Files.exists(file) ? file.toRealPath() : file.toAbsolutePath();
        Files.createDirectories(target.getParent());
        Path beside = target.resolveSibling(target.getFileName() + "." + UUID.randomUUID() + ".writing");
        try
        {
            try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(beside, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)))
            {
                contents.writeTo(out);
            }
            moveOver(beside, target);
        }
        finally
        {
            Files.deleteIfExists(beside);
        }
    }

    private static void moveOver(Path beside, Path file) throws IOException
    {
        try
        {
            Files.move(beside, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (AtomicMoveNotSupportedException e)
        {
            Files.move(beside, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** The contents of a file. */
    @FunctionalInterface
    public interface Contents
    {
        /**
         * Writes the contents.
         *
         * @param out the stream to write to, closed by the caller
         * @throws IOException if writing fails
         */
        void writeTo(OutputStream out) throws IOException;
    }
}
