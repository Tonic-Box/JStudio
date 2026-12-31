package com.tonic.ui.file;

import com.tonic.ui.core.task.BackgroundTask;
import com.tonic.util.Failures;
import com.tonic.util.SafeFiles;

import javax.imageio.ImageIO;
import javax.swing.JOptionPane;
import java.awt.Component;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Asks where to save what a window shows, and saves it there. */
public final class FileExports
{

    private FileExports()
    {
    }

    /**
     * Asks for a file and writes a text to it as UTF-8, in the background, telling the user when that fails.
     *
     * @param parent the component to show the dialogs over
     * @param title the dialog title
     * @param name the suggested file name
     * @param kind what such files are called
     * @param extensions the extensions offered, without dots, the first being that of a name typed without one
     * @param text makes the text for the chosen file, off the event thread
     * @param written receives the file once it was written
     */
    public static void saveText(Component parent, String title, String name, String kind, List<String> extensions, Function<File, String> text, Consumer<File> written)
    {
        save(parent, title, FileDialogs.save(parent, title, name, kind, extensions.toArray(new String[0])), file ->
        {
            byte[] bytes = text.apply(file).getBytes(StandardCharsets.UTF_8);
            return out -> out.write(bytes);
        }, written);
    }

    /**
     * Asks for a file and writes an image to it as PNG, in the background, telling the user when that is done or fails.
     *
     * @param parent the component to show the dialogs over
     * @param title the dialog title
     * @param name the suggested file name
     * @param image draws the image, off the event thread
     */
    public static void savePng(Component parent, String title, String name, Supplier<BufferedImage> image)
    {
        save(parent, title, FileDialogs.save(parent, title, name, "PNG images", "png"), file ->
        {
            BufferedImage drawn = image.get();
            return out -> ImageIO.write(drawn, "PNG", out);
        }, written -> showWritten(parent, title, written));
    }

    /**
     * Tells the user where a file was written.
     *
     * @param parent the component to show the dialog over
     * @param title the dialog title
     * @param file the file
     */
    public static void showWritten(Component parent, String title, File file)
    {
        JOptionPane.showMessageDialog(parent, "Exported to: " + file.getAbsolutePath(), title, JOptionPane.INFORMATION_MESSAGE);
    }

    private static void save(Component parent, String title, File file, Function<File, SafeFiles.Contents> contents, Consumer<File> written)
    {
        if (file == null)
        {
            return;
        }
        BackgroundTask.start("Writing " + file.getName(), progress ->
        {
            SafeFiles.write(file.toPath(), contents.apply(file));
            return file;
        }, written, failure -> showFailure(parent, file, title, failure));
    }

    private static void showFailure(Component parent, File file, String title, Throwable failure)
    {
        JOptionPane.showMessageDialog(parent, file.getName() + " could not be written: " + Failures.describe(failure), title, JOptionPane.ERROR_MESSAGE);
    }
}
