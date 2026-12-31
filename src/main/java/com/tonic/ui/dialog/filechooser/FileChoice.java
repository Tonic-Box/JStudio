package com.tonic.ui.dialog.filechooser;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.io.File;
import java.nio.file.InvalidPathException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What the name typed in a file chooser comes to. */
@Getter(AccessLevel.PACKAGE)
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class FileChoice
{

    /** What happens next. */
    enum Outcome
    {
        /** The files are the answer. */
        CHOSEN,
        /** The file is the answer once the user agrees to replace it. */
        REPLACE,
        /** The file is a directory to go to. */
        GO_TO,
        /** The name cannot be used. */
        PROBLEM
    }

    private static final Pattern NAMES = Pattern.compile("\"([^\"]+)\"|([^\";]+)");

    private final Outcome outcome;
    private final List<File> files;
    private final String problem;

    /**
     * Looks up what was typed. Reads the disk, so it must run off the event thread.
     *
     * @param request what is asked for
     * @param directory the directory that names are relative to
     * @param text a file name or path, with or without quotes, or several of them where several files can be chosen
     * @return what it comes to
     */
    static FileChoice of(FileChooserRequest request, File directory, String text)
    {
        List<File> files = new ArrayList<>();
        for (String name : names(request, directory, text))
        {
            File file = resolve(directory, name);
            if (file == null)
            {
                return problem(name + " is not a valid file name.");
            }
            files.add(file);
        }
        switch (request.getMode())
        {
            case SAVE_FILE:
                return save(files.get(0), request.getFilter());
            case SELECT_DIRECTORY:
                return open(files, false, true);
            default:
                return files.size() == 1 && files.get(0).isDirectory() ? new FileChoice(Outcome.GO_TO, files, null) : open(files, true, request.getMode() == FileChooserMode.OPEN_FILE_OR_DIRECTORY);
        }
    }

    private static List<String> names(FileChooserRequest request, File directory, String text)
    {
        String whole = text.length() > 2 && text.startsWith("\"") && text.endsWith("\"") ? text.substring(1, text.length() - 1) : text;
        File file = resolve(directory, whole);
        List<String> names = new ArrayList<>();
        if (request.isSeveral() && (file == null || !file.exists()))
        {
            Matcher matcher = NAMES.matcher(text);
            while (matcher.find())
            {
                String name = (matcher.group(1) != null ? matcher.group(1) : matcher.group(2)).trim();
                if (!name.isEmpty())
                {
                    names.add(name);
                }
            }
        }
        return names.isEmpty() ? List.of(whole) : names;
    }

    private static File resolve(File directory, String name)
    {
        try
        {
            return directory.toPath().resolve(name).normalize().toFile();
        }
        catch (InvalidPathException e)
        {
            return null;
        }
    }

    private static FileChoice open(List<File> files, boolean filesAllowed, boolean directoriesAllowed)
    {
        for (File file : files)
        {
            if (!file.exists())
            {
                return problem(file.getPath() + " does not exist.");
            }
            if (!(file.isDirectory() ? directoriesAllowed : filesAllowed))
            {
                return problem(file.getPath() + (filesAllowed ? " is a folder." : " is not a folder."));
            }
        }
        return new FileChoice(Outcome.CHOSEN, files, null);
    }

    private static FileChoice save(File typed, ExtensionFileFilter filter)
    {
        if (typed.isDirectory())
        {
            return new FileChoice(Outcome.GO_TO, List.of(typed), null);
        }
        File file = typed.exists() || filter.accepts(typed.getName()) ? typed : new File(typed.getPath() + '.' + filter.getExtensions().get(0));
        if (file.isDirectory())
        {
            return problem(file.getPath() + " is a folder.");
        }
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory())
        {
            return problem("The folder " + parent + " does not exist.");
        }
        return new FileChoice(file.exists() ? Outcome.REPLACE : Outcome.CHOSEN, List.of(file), null);
    }

    private static FileChoice problem(String text)
    {
        return new FileChoice(Outcome.PROBLEM, List.of(), text);
    }
}
