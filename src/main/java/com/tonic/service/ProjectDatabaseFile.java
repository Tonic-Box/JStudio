package com.tonic.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.tonic.model.Bookmark;
import com.tonic.model.Breakpoint;
import com.tonic.model.Comment;
import com.tonic.model.ProjectDatabase;
import com.tonic.model.Renames;
import com.tonic.util.SafeFiles;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Reads and writes project databases as JSON files. */
final class ProjectDatabaseFile
{

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ProjectDatabaseFile()
    {
    }

    /**
     * Writes a database, leaving an existing file unchanged when that fails.
     *
     * @param database the database
     * @param file the file to create or replace
     * @throws IOException if the file cannot be written
     */
    static void write(ProjectDatabase database, File file) throws IOException
    {
        Document document = new Document();
        document.version = database.getVersion();
        document.target = new Target();
        document.target.path = database.getTargetPath();
        document.target.hash = database.getTargetHash();
        document.created = database.getCreated();
        document.modified = database.getModified();
        document.comments = database.getComments().getAllComments();
        document.bookmarks = database.getBookmarks().getAll();
        document.breakpoints = database.getBreakpoints().getAll();
        document.quickSlots = database.getBookmarks().getQuickSlotIds();
        document.names = database.getRenames();
        document.libraries = database.getLibraries().stream().map(File::getAbsolutePath).collect(Collectors.toList());
        byte[] text = GSON.toJson(document).getBytes(StandardCharsets.UTF_8);
        SafeFiles.write(file.toPath(), out -> out.write(text));
    }

    /**
     * Reads a database.
     *
     * @param file the file
     * @return the database, with what the file does not have left at its default and comments or bookmarks without a class dropped
     * @throws IOException if the file cannot be read or is no project database
     */
    static ProjectDatabase read(File file) throws IOException
    {
        Document document;
        try
        {
            document = GSON.fromJson(Files.readString(file.toPath()), Document.class);
        }
        catch (JsonParseException e)
        {
            throw new IOException(file.getName() + " is not a JStudio project: " + e.getMessage(), e);
        }
        if (document == null)
        {
            throw new IOException(file.getName() + " is empty");
        }

        ProjectDatabase database = new ProjectDatabase();
        if (document.version != null)
        {
            database.setVersion(document.version);
        }
        if (document.target != null)
        {
            database.setTargetPath(document.target.path);
            database.setTargetHash(document.target.hash);
        }
        if (document.created != null)
        {
            database.setCreated(document.created);
        }
        if (document.modified != null)
        {
            database.setModified(document.modified);
        }
        database.getComments().setComments(document.comments == null ? List.of() : usable(document.comments));
        database.getBookmarks().setBookmarks(document.bookmarks);
        if (document.breakpoints != null)
        {
            database.getBreakpoints().setAll(document.breakpoints);
        }
        if (document.quickSlots != null)
        {
            database.getBookmarks().restoreQuickSlots(document.quickSlots);
        }
        database.setRenames(document.names);
        if (document.libraries != null)
        {
            database.setLibraries(document.libraries.stream().map(File::new).collect(Collectors.toList()));
        }
        return database;
    }

    private static List<Comment> usable(List<Comment> comments)
    {
        List<Comment> usable = comments.stream().filter(comment -> comment.getClassName() != null).collect(Collectors.toList());
        for (Comment comment : usable)
        {
            comment.setType(Objects.requireNonNullElse(comment.getType(), Comment.Type.LINE));
            if (comment.getText() == null)
            {
                comment.setText("");
            }
        }
        return usable;
    }

    private static final class Document
    {
        private String version;
        private Target target;
        private Long created;
        private Long modified;
        private List<Comment> comments;
        private List<Bookmark> bookmarks;
        private List<Breakpoint> breakpoints;
        private Map<Integer, String> quickSlots;
        private Renames names;
        private List<String> libraries;
    }

    private static final class Target
    {
        private String path;
        private String hash;
    }
}
