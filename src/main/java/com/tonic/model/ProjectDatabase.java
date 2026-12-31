package com.tonic.model;

import lombok.Getter;

import java.io.File;
import java.util.List;

/** The saved per-target project data (comments, bookmarks and libraries) stored beside the target in a .jstudio file. */
@Getter
public class ProjectDatabase
{

    public static final String VERSION = "1.0";
    public static final String FILE_EXTENSION = ".jstudio";

    private String version;
    private String targetPath;
    private String targetHash;
    private long created;
    private long modified;

    private final CommentStore comments;
    private final BookmarkStore bookmarks;
    private final BreakpointStore breakpoints = new BreakpointStore();

    /** What was renamed from the target to the names the comments and bookmarks go by. */
    private Renames renames;

    /** The jars and directories to look up missing classes in. */
    private List<File> libraries;

    /** Creates an empty database stamped with the current format version and time. */
    public ProjectDatabase()
    {
        this.version = VERSION;
        this.created = System.currentTimeMillis();
        this.modified = this.created;
        this.comments = new CommentStore();
        this.bookmarks = new BookmarkStore();
        this.renames = Renames.NONE;
        this.libraries = List.of();
    }

    /**
     * Creates an empty database for a target.
     *
     * @param targetFile the analyzed jar or class file
     */
    public ProjectDatabase(File targetFile)
    {
        this();
        this.targetPath = targetFile.getAbsolutePath();
    }

    /**
     * Sets the format version read from disk.
     *
     * @param version the format version
     */
    public void setVersion(String version)
    {
        this.version = version;
    }

    /**
     * Sets the target's path.
     *
     * @param targetPath the target's absolute path
     */
    public void setTargetPath(String targetPath)
    {
        this.targetPath = targetPath;
    }

    /**
     * Sets the hash of the target's contents.
     *
     * @param targetHash the content hash
     */
    public void setTargetHash(String targetHash)
    {
        this.targetHash = targetHash;
    }

    /**
     * Sets the creation time.
     *
     * @param created the creation time in epoch milliseconds
     */
    public void setCreated(long created)
    {
        this.created = created;
    }

    /**
     * Sets the last-modified time.
     *
     * @param modified the modification time in epoch milliseconds
     */
    public void setModified(long modified)
    {
        this.modified = modified;
    }

    /** Sets the last-modified time to now. */
    public void touch()
    {
        this.modified = System.currentTimeMillis();
    }

    /**
     * Moves the comments and bookmarks along with what they are on.
     *
     * @param since what was renamed
     * @param now what was renamed from the target to the project as it is
     */
    public void follow(Renames since, Renames now)
    {
        if (!since.isEmpty())
        {
            comments.follow(since);
            bookmarks.follow(since);
            breakpoints.move(place -> place.after(since));
        }
        renames = now;
    }

    /**
     * Sets what was renamed from the target to the names the comments and bookmarks go by.
     *
     * @param renames the renames, or null for none
     */
    public void setRenames(Renames renames)
    {
        this.renames = renames != null ? renames : Renames.NONE;
    }

    /**
     * Sets where missing classes are looked up.
     *
     * @param libraries the jars and directories
     */
    public void setLibraries(List<File> libraries)
    {
        this.libraries = List.copyOf(libraries);
    }

    /**
     * The target's file name.
     *
     * @return the file name, or Untitled when no target is set
     */
    public String getTargetFileName()
    {
        if (targetPath == null)
        {
            return "Untitled";
        }
        File f = new File(targetPath);
        return f.getName();
    }

    /**
     * Derives the project file name for a target: its name without the extension, plus .jstudio.
     *
     * @param targetFile the analyzed jar or class file
     * @return the project file name
     */
    public static String getProjectFileName(File targetFile)
    {
        String name = targetFile.getName();
        int dot = name.lastIndexOf('.');
        if (dot > 0)
        {
            name = name.substring(0, dot);
        }
        return name + FILE_EXTENSION;
    }

    /**
     * Locates the project file beside a target.
     *
     * @param targetFile the analyzed jar or class file
     * @return the project file in the target's directory
     */
    public static File getDefaultProjectFile(File targetFile)
    {
        return new File(targetFile.getParentFile(), getProjectFileName(targetFile));
    }

    @Override
    public String toString()
    {
        return "ProjectDatabase{" +
                "target=" + getTargetFileName() +
                ", comments=" + comments.getCommentCount() +
                ", bookmarks=" + bookmarks.getBookmarkCount() +
                ", libraries=" + libraries.size() +
                '}';
    }
}
