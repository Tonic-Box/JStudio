package com.tonic.service;

import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.util.Hashes;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import lombok.Getter;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The classes and resources held by a jar, a class file or a directory of class files, read into memory. Class files a project cannot show as a class of its own are kept as resources, entries that cannot be read are logged and left out. */
final class ProjectReader
{

    private static final String CLASS_SUFFIX = ".class";
    private static final String VERSIONS_FOLDER = "META-INF/versions/";

    @Getter
    private final List<ClassFile> classes = new ArrayList<>();
    @Getter
    private final List<ResourceEntryModel> resources = new ArrayList<>();
    /** Where in the jar each class is, by internal name, or empty when all of them are where their names say. */
    private final Map<String, String> classPaths = new HashMap<>();
    private final Set<String> classNames = new HashSet<>();
    private final List<String> entryHashes = new ArrayList<>();
    private int versioned;
    private final ProjectService.ProgressCallback progress;

    private ProjectReader(ProjectService.ProgressCallback progress)
    {
        this.progress = progress;
    }

    /**
     * Reads a jar or zip, a class file, or the class files under a directory.
     *
     * @param source the file or directory
     * @param progress told about each entry
     * @return what was read
     * @throws IOException if the source does not exist, is of another kind or cannot be read
     */
    static ProjectReader read(File source, ProjectService.ProgressCallback progress) throws IOException
    {
        if (!source.exists())
        {
            throw new IOException("File not found: " + source.getAbsolutePath());
        }

        ProjectReader reader = new ProjectReader(progress);
        String name = source.getName().toLowerCase(Locale.ROOT);
        if (source.isDirectory())
        {
            reader.readDirectory(source.toPath());
        }
        else if (name.endsWith(".jar") || name.endsWith(".zip"))
        {
            reader.readJar(source);
        }
        else if (name.endsWith(CLASS_SUFFIX))
        {
            byte[] bytes = Files.readAllBytes(source.toPath());
            reader.classes.add(new ClassFile(new ByteArrayInputStream(bytes)));
            reader.remember(source.getName(), bytes);
        }
        else
        {
            throw new IOException("Unsupported file type: " + source.getName());
        }
        return reader;
    }

    private void readJar(File source) throws IOException
    {
        try (JarFile jar = new JarFile(source))
        {
            List<JarEntry> entries = Collections.list(jar.entries()).stream().filter(entry -> !entry.isDirectory()).collect(Collectors.toList());
            int read = 0;
            for (JarEntry entry : entries)
            {
                try (InputStream in = jar.getInputStream(entry))
                {
                    addEntry(entry.getName(), in.readAllBytes());
                }
                catch (IOException | RuntimeException e)
                {
                    logFailure(entry.getName(), e);
                }
                progress.onProgress(++read, entries.size(), "Reading " + entry.getName());
            }
        }
        if (classPaths.entrySet().stream().allMatch(placed -> placed.getValue().equals(placed.getKey() + CLASS_SUFFIX)))
        {
            classPaths.clear();
        }
        if (versioned > 0)
        {
            ConsoleLogService.getInstance().warn(versioned + " class files for certain Java versions (" + VERSIONS_FOLDER + ") are kept as resources, which edits and renames do not reach");
        }
    }

    private void readDirectory(Path root) throws IOException
    {
        List<Path> files;
        try (Stream<Path> found = Files.walk(root))
        {
            files = found.filter(path -> path.toString().endsWith(CLASS_SUFFIX) && Files.isRegularFile(path)).collect(Collectors.toList());
        }
        int read = 0;
        for (Path file : files)
        {
            String name = root.relativize(file).toString().replace(File.separatorChar, '/');
            try
            {
                byte[] bytes = Files.readAllBytes(file);
                remember(name, bytes);
                classes.add(new ClassFile(new ByteArrayInputStream(bytes)));
            }
            catch (IOException | RuntimeException e)
            {
                logFailure(name, e);
            }
            progress.onProgress(++read, files.size(), "Reading " + name);
        }
    }

    private void addEntry(String path, byte[] bytes)
    {
        remember(path, bytes);
        boolean forVersion = path.startsWith(VERSIONS_FOLDER);
        ClassFile read = path.endsWith(CLASS_SUFFIX) && !forVersion ? parsed(path, bytes) : null;
        if (read != null)
        {
            classes.add(read);
            classPaths.put(read.getClassName(), path);
            return;
        }
        versioned += forVersion && path.endsWith(CLASS_SUFFIX) ? 1 : 0;
        resources.add(new ResourceEntryModel(path, bytes));
    }

    private ClassFile parsed(String path, byte[] bytes)
    {
        try
        {
            ClassFile read = new ClassFile(new ByteArrayInputStream(bytes));
            if (classNames.add(read.getClassName()))
            {
                return read;
            }
            ConsoleLogService.getInstance().warn(path + " has the class " + read.getClassName() + " a second time and is kept as a resource");
        }
        catch (IOException | RuntimeException e)
        {
            ConsoleLogService.getInstance().error("Failed to read " + path + " as a class, so it is kept as a resource - " + e.getMessage());
        }
        return null;
    }

    private void remember(String name, byte[] bytes)
    {
        entryHashes.add(name + ' ' + Hashes.of(bytes));
    }

    private static void logFailure(String name, Exception failure)
    {
        ConsoleLogService.getInstance().error("Failed to read " + name + " - " + failure.getMessage());
    }

    /** @return a hash of the names and contents of everything read, whatever order it was in */
    String fingerprint()
    {
        Collections.sort(entryHashes);
        return Hashes.of(String.join("\n", entryHashes).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Makes a project of what was read.
     *
     * @param source the file or directory it was read from
     * @return the project
     */
    ProjectModel toProject(File source)
    {
        ProjectModel project = new ProjectModel();
        project.setProjectName(source.getName());
        project.setSourceFile(source);
        project.setSourceFingerprint(fingerprint());
        project.setClassPool(new ClassPool());
        addTo(project);
        project.takeChanges();
        return project;
    }

    /**
     * Adds what was read to a project, in place of classes and resources of the same names.
     *
     * @param project the project
     */
    void addTo(ProjectModel project)
    {
        classes.forEach(project::addClass);
        project.addEntryPaths(classPaths);
        resources.forEach(project::addResource);
    }
}
