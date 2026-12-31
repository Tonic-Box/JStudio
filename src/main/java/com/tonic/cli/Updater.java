package com.tonic.cli;

import java.io.File;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** The external update applier, run as its own JVM from the downloaded jar: it swaps the new jar over the target once the old JVM releases it, then relaunches JStudio. */
public final class Updater
{

    private static final int MAX_ATTEMPTS = 120;
    private static final long RETRY_DELAY_MS = 500;

    private Updater()
    {
    }

    /**
     * Copies the downloaded jar beside the target, moves it over the target as soon as the lock releases, and relaunches the target, which is the old one if that never worked.
     *
     * @param args the target jar path, then the downloaded jar path; with fewer than two it does nothing
     */
    public static void main(String[] args)
    {
        if (args.length < 2)
        {
            return;
        }
        Path target = Path.of(args[0]).toAbsolutePath();
        Path source = Path.of(args[1]);
        Path complete = target.resolveSibling(target.getFileName() + ".update");
        try
        {
            Files.copy(source, complete, StandardCopyOption.REPLACE_EXISTING);
            if (moveOver(complete, target))
            {
                deleteQuietly(source);
            }
        }
        catch (IOException ignored)
        {
        }
        finally
        {
            deleteQuietly(complete);
        }
        relaunch(target);
    }

    private static boolean moveOver(Path complete, Path target)
    {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++)
        {
            try
            {
                Files.move(complete, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                return true;
            }
            catch (IOException e)
            {
                sleep(RETRY_DELAY_MS);
            }
        }
        return false;
    }

    private static void relaunch(Path jar)
    {
        try
        {
            new ProcessBuilder(javaBinary(), "-jar", jar.toString())
                    .directory(jar.getParent().toFile())
                    .redirectOutput(Redirect.DISCARD)
                    .redirectError(Redirect.DISCARD)
                    .start();
        }
        catch (IOException ignored)
        {
        }
    }

    private static String javaBinary()
    {
        String home = System.getProperty("java.home");
        boolean windows = System.getProperty("os.name", "").toLowerCase().contains("win");
        return home + File.separator + "bin" + File.separator + (windows ? "java.exe" : "java");
    }

    private static void deleteQuietly(Path path)
    {
        try
        {
            Files.deleteIfExists(path);
        }
        catch (IOException ignored)
        {
        }
    }

    private static void sleep(long ms)
    {
        try
        {
            Thread.sleep(ms);
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
    }
}
