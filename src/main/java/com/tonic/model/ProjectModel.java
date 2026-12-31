package com.tonic.model;

import com.tonic.yabr.analysis.xref.XrefBuilder;
import com.tonic.yabr.analysis.xref.XrefDatabase;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.util.Hashes;
import lombok.Getter;
import lombok.Setter;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

/** The open project: its class entries (user classes marked apart from library ones), resources, class pool and xref database, with a record of what was changed, an unsaved-edits flag and a bytecode version. */
public class ProjectModel
{

    private final Map<String, String> entryPaths = new ConcurrentHashMap<>();
    @Getter
    private String projectName;
    @Getter
    private File sourceFile;
    @Getter
    private volatile ClassPool classPool;

    /** The jars and directories classes are looked up in that the project does not have itself. */
    @Getter
    private volatile List<File> libraries = List.of();

    /** What the classes and members that were renamed since the project was read from its source file are called now. */
    @Getter
    private volatile Renames renames = Renames.NONE;
    /** What was renamed since the project was opened. */
    @Getter
    private volatile Renames renamesSinceOpened = Renames.NONE;
    private final Map<String, ClassEntryModel> classEntries = new ConcurrentHashMap<>();
    private final Set<String> userClassNames = ConcurrentHashMap.newKeySet();
    private final Map<String, ResourceEntryModel> resources = Collections.synchronizedMap(new LinkedHashMap<>());
    private final ProjectChange.Recorder changes = new ProjectChange.Recorder();

    /** Held while the project is edited, so that edits do not overlap. */
    @Getter
    private final ReentrantLock editLock = new ReentrantLock();

    /** Whether the project holds edits that were not saved. */
    @Getter
    @Setter
    private volatile boolean dirty;

    /** Whether the classes or resources were edited since they were read from the source file, saved or not. */
    @Getter
    @Setter
    private volatile boolean edited;

    /** The hash of what was read from the source file, or null for a project without one. */
    @Getter
    @Setter
    private String sourceFingerprint;

    /** The project file the project was opened through, or null to use the one beside the source file. */
    @Getter
    @Setter
    private File databaseFile;
    private static final AtomicLong VERSIONS = new AtomicLong();

    /** Version of the project's bytecode, unique across every project in this run and changed on every mutation; the VM keys its cached class snapshot on it. */
    @Getter
    private volatile long bytecodeVersion = VERSIONS.incrementAndGet();
    private final DerivedValue<CallGraph> callGraph = new DerivedValue<>(this::getBytecodeVersion, () -> CallGraph.build(getClassPool()));
    private final DerivedValue<XrefDatabase> xrefDatabase = new DerivedValue<>(this::getBytecodeVersion, () -> new XrefBuilder(getClassPool()).build());

    /** Creates an empty project named Untitled with no class pool. */
    public ProjectModel()
    {
        this.projectName = "Untitled";
        this.classPool = null;
    }

    /**
     * Sets the class pool without adding class entries for its classes.
     *
     * @param classPool the class pool
     */
    public void setClassPool(ClassPool classPool)
    {
        this.classPool = classPool;
    }

    /**
     * Sets where classes are looked up that the project does not have itself, in place of what was set before. Nothing in them becomes part of the project.
     *
     * @param files the jars and directories
     * @throws IOException if one cannot be read, in which case nothing changes
     */
    public void setLibraries(List<File> files) throws IOException
    {
        ClassPool previous = classPool;
        ClassPool next = ClassPools.withLibraries(files);
        previous.getClasses().forEach(next::put);
        classPool = next;
        libraries = List.copyOf(files);
        everyClassChanged();
        previous.close();
    }

    /**
     * Lets go of the library files, whose classes that were not needed so far cannot be found any more. The project's own classes stay as they are.
     *
     * @throws IOException if one cannot be closed
     */
    public void releaseLibraries() throws IOException
    {
        if (classPool != null)
        {
            classPool.close();
        }
    }

    /**
     * Returns the call graph of the classes as they are now. It is built when it is asked for first and after changes, which takes a while for a large project.
     *
     * @return the call graph
     */
    public CallGraph callGraph()
    {
        return callGraph.get();
    }

    /**
     * Returns the references between the classes as they are now. They are collected when they are asked for first and after changes, which takes a while for a large project.
     *
     * @return the references
     */
    public XrefDatabase xrefDatabase()
    {
        return xrefDatabase.get();
    }

    /**
     * Tells whether the references between the classes can be had without collecting them first.
     *
     * @return true if they were collected since the last change
     */
    public boolean isXrefDatabaseReady()
    {
        return xrefDatabase.isReady();
    }

    private void touch()
    {
        bytecodeVersion = VERSIONS.incrementAndGet();
    }

    /**
     * Reports what was added, removed, renamed and changed since the last call, and starts over.
     *
     * @return the changes, empty when there were none
     */
    public ProjectChange takeChanges()
    {
        return changes.take();
    }

    /**
     * Adds a user class, or gives the class the project already has under that name the new bytecode.
     *
     * @param classFile the parsed class
     * @return the class's entry
     */
    public ClassEntryModel addClass(ClassFile classFile)
    {
        String className = classFile.getClassName();
        ClassEntryModel held = classEntries.get(className);
        if (held != null)
        {
            held.updateClassFile(classFile);
            return held;
        }
        if (classPool != null)
        {
            classPool.put(classFile);
        }
        ClassEntryModel entry = new ClassEntryModel(classFile);
        entry.setProject(this);
        classEntries.put(className, entry);
        entry.invalidateSource();
        userClassNames.add(className);
        changes.classAdded(className);
        recordEnclosing(entry);
        touch();
        return entry;
    }

    /**
     * Removes a class from the project and its class pool and gives up the source of every class.
     *
     * @param className the class's internal name, with slashes
     * @return true if the class was removed, false if it was not in the project
     */
    public boolean removeClass(String className)
    {
        return !removeClasses(List.of(className)).isEmpty();
    }

    /**
     * Removes classes from the project and its class pool and gives up the source of every class.
     *
     * @param classNames the internal names of the classes, with slashes
     * @return the names that were in the project
     */
    public Set<String> removeClasses(Collection<String> classNames)
    {
        Set<String> removed = new LinkedHashSet<>();
        for (String className : classNames)
        {
            ClassEntryModel entry = classEntries.remove(className);
            if (entry == null)
            {
                continue;
            }
            userClassNames.remove(className);
            if (classPool != null)
            {
                classPool.remove(entry.getClassFile());
            }
            changes.classRemoved(className);
            removed.add(className);
        }
        if (!removed.isEmpty())
        {
            invalidateAllSources();
            touch();
        }
        return removed;
    }

    void classChanged(ClassEntryModel entry)
    {
        if (classPool != null && classEntries.get(entry.getClassName()) == entry)
        {
            classPool.put(entry.getClassFile());
        }
        changes.classChanged(entry.getClassName());
        recordEnclosing(entry);
        touch();
    }

    /** Rebuilds every class's members and display data and drops everything cached from bytecode, after a change in place that may have reached any class, such as a rename of a member. */
    public void everyClassChanged()
    {
        for (ClassEntryModel entry : classEntries.values())
        {
            entry.rebuild();
        }
        changes.everyClassChanged();
        touch();
    }

    /**
     * Looks up a class entry.
     *
     * @param internalName the class's internal name, with slashes
     * @return the entry, or null if the name is null or not in the project
     */
    public ClassEntryModel getClass(String internalName)
    {
        return internalName == null ? null : classEntries.get(internalName);
    }

    /**
     * Finds what the project has now for a class that was picked earlier, which may have been removed or replaced since.
     *
     * @param picked the class
     * @return the class of that name
     * @throws IllegalStateException if there is none any more
     */
    public ClassEntryModel current(ClassEntryModel picked)
    {
        ClassEntryModel now = getClass(picked.getClassName());
        if (now == null)
        {
            throw new IllegalStateException(picked.getClassName() + " is not in the project any more");
        }
        return now;
    }

    /**
     * Finds what the project has now for a method that was picked earlier, whose code may have been replaced since.
     *
     * @param picked the method
     * @return the method of that name and descriptor
     * @throws IllegalStateException if there is none any more
     */
    public MethodEntryModel current(MethodEntryModel picked)
    {
        MethodEntryModel now = current(picked.getOwner()).getMethod(picked.getName(), picked.getDescriptor());
        if (now == null)
        {
            throw new IllegalStateException(picked.getOwner().getClassName() + "." + picked.getName() + picked.getDescriptor() + " is not in the project any more");
        }
        return now;
    }

    /**
     * Lists every class entry, user and library.
     *
     * @return a new list of the entries
     */
    public List<ClassEntryModel> getAllClasses()
    {
        return new ArrayList<>(classEntries.values());
    }

    /** Gives up the source of every class, so that each is decompiled again from its current bytecode when it is next shown. */
    public void invalidateAllSources()
    {
        for (ClassEntryModel entry : classEntries.values())
        {
            entry.invalidateSource();
        }
    }

    /**
     * Counts the project's classes a class is declared inside of.
     *
     * @param entry the class
     * @return how many, 0 for a top-level class
     */
    public int nestingDepthOf(ClassEntryModel entry)
    {
        return enclosingClassesOf(entry).size();
    }

    private Set<ClassEntryModel> enclosingClassesOf(ClassEntryModel entry)
    {
        Set<ClassEntryModel> enclosing = new LinkedHashSet<>();
        ClassEntryModel at = getClass(entry.getEnclosingClassName());
        while (at != null && at != entry && enclosing.add(at))
        {
            at = getClass(at.getEnclosingClassName());
        }
        return enclosing;
    }

    private void recordEnclosing(ClassEntryModel entry)
    {
        enclosingClassesOf(entry).forEach(enclosing -> changes.enclosingClassAffected(enclosing.getClassName()));
    }

    void invalidateEnclosingSource(ClassEntryModel nested)
    {
        ClassEntryModel enclosing = getClass(nested.getEnclosingClassName());
        if (enclosing != null && enclosing != nested)
        {
            enclosing.invalidateSource();
        }
    }

    /**
     * Lists the classes the user loaded, excluding library and JDK classes.
     *
     * @return a new list of the user class entries
     */
    public List<ClassEntryModel> getUserClasses()
    {
        return classEntries.values().stream()
                .filter(c -> userClassNames.contains(c.getClassName()))
                .collect(Collectors.toList());
    }

    /**
     * Reports whether a class was loaded by the user rather than from a library or the JDK.
     *
     * @param className the class's internal name, with slashes
     * @return true if it is a user class, false if it is not or the name is null
     */
    public boolean isUserClass(String className)
    {
        return className != null && userClassNames.contains(className);
    }

    /**
     * The names of the classes the user loaded.
     *
     * @return a read-only live view of the user class internal names
     */
    public Set<String> getUserClassNames()
    {
        return Collections.unmodifiableSet(userClassNames);
    }

    /**
     * Lists the classes in exactly one package, not its subpackages.
     *
     * @param packageName the dotted package name, empty for the default package
     * @return a new list of the matching entries
     */
    public List<ClassEntryModel> getClassesInPackage(String packageName)
    {
        List<ClassEntryModel> result = new ArrayList<>();
        for (ClassEntryModel entry : classEntries.values())
        {
            if (entry.getPackageName().equals(packageName))
            {
                result.add(entry);
            }
        }
        return result;
    }

    /**
     * Lists the distinct dotted package names, sorted.
     *
     * @return a new sorted list of package names, with the empty string for the default package
     */
    public List<String> getPackages()
    {
        return classEntries.values().stream().map(ClassEntryModel::getPackageName).distinct().sorted().collect(Collectors.toList());
    }

    /**
     * Counts the class entries, user and library.
     *
     * @return the number of class entries
     */
    public int getClassCount()
    {
        return classEntries.size();
    }

    /**
     * Adds a resource, replacing any at the same path.
     *
     * @param resource the resource
     */
    public void addResource(ResourceEntryModel resource)
    {
        resources.put(resource.getPath(), resource);
        changes.resourceAdded(resource.getPath());
        touch();
    }

    /**
     * Removes a resource.
     *
     * @param path the resource's path inside the project
     * @return true if the resource was removed, false if it was not in the project
     */
    public boolean removeResource(String path)
    {
        if (resources.remove(path) == null)
        {
            return false;
        }
        changes.resourceRemoved(path);
        touch();
        return true;
    }

    /**
     * Looks up a resource.
     *
     * @param path the resource's path inside the project
     * @return the resource, or null if none is at that path
     */
    public ResourceEntryModel getResource(String path)
    {
        return resources.get(path);
    }

    /**
     * The project's resources, in insertion order.
     *
     * @return a new list of the resources
     */
    public List<ResourceEntryModel> getAllResources()
    {
        synchronized (resources)
        {
            return new ArrayList<>(resources.values());
        }
    }

    /**
     * Counts the resources.
     *
     * @return the number of resources
     */
    public int getResourceCount()
    {
        return resources.size();
    }

    /** Removes every class and resource, empties the class pool and xref database, and clears the dirty flag. */
    public void clear()
    {
        classEntries.clear();
        userClassNames.clear();
        resources.clear();
        if (classPool != null)
        {
            classPool.getClasses().forEach(classPool::remove);
        }
        dirty = false;
        edited = false;
        changes.take();
        touch();
    }

    /**
     * Sets the name shown for the project.
     *
     * @param projectName the project name
     */
    public void setProjectName(String projectName)
    {
        this.projectName = projectName;
    }

    /**
     * Sets the file the project was loaded from.
     *
     * @param sourceFile the jar, directory or class file
     */
    public void setSourceFile(File sourceFile)
    {
        this.sourceFile = sourceFile;
    }

    /**
     * Finds a class by internal name, then dotted name, then trailing name segments such as the simple name.
     *
     * @param name the internal, dotted or simple class name
     * @return the exact match, else the alphabetically first class whose name ends with the given segments, or null if the name is null or nothing matches
     */
    public ClassEntryModel findClassByName(String name)
    {
        if (name == null || name.isEmpty())
        {
            return null;
        }

        ClassEntryModel entry = classEntries.get(name);
        if (entry != null)
        {
            return entry;
        }

        String internalName = name.replace('.', '/');
        entry = classEntries.get(internalName);
        if (entry != null)
        {
            return entry;
        }

        String suffix = "/" + internalName;
        String best = null;
        for (String key : classEntries.keySet())
        {
            if (key.endsWith(suffix) && (best == null || key.compareTo(best) < 0))
            {
                best = key;
            }
        }
        return best != null ? classEntries.get(best) : null;
    }

    /**
     * Follows renames that have been applied to the class pool: looks each class up by its new name from now on and rebuilds every class, as any of them may refer to what was renamed.
     *
     * @param since the renames
     */
    public void renamed(Renames since)
    {
        moveEntries(since);
        renames = renames.then(since);
        everyClassChanged();
    }

    /**
     * Records where classes are in their jar.
     *
     * @param paths the entry path of each class, by internal name; classes that are where their names say may be left out
     */
    public void addEntryPaths(Map<String, String> paths)
    {
        entryPaths.putAll(paths);
    }

    /**
     * Tells where a class goes in a jar of the project: where it was read from, for one that is new where the class around it or another of its package is, and otherwise where its name says.
     *
     * @param className the internal name of the class
     * @return the entry path
     */
    public String entryPathOf(String className)
    {
        String path = entryPaths.get(className);
        if (path != null)
        {
            return path;
        }
        int inner = className.indexOf('$', 1);
        String folder = inner < 0 ? null : folderOf(className.substring(0, inner));
        return (folder != null ? folder : folderOfPackage(className.substring(0, className.lastIndexOf('/') + 1))) + fileOf(className);
    }

    private String folderOfPackage(String packagePath)
    {
        return entryPaths.keySet().stream().filter(name -> name.lastIndexOf('/') + 1 == packagePath.length() && name.startsWith(packagePath)).map(this::folderOf).filter(Objects::nonNull).findFirst().orElse("");
    }

    /** The folder of the jar the package of a class starts in, or null when that is not known. */
    private String folderOf(String className)
    {
        String path = entryPaths.get(className);
        return path != null && path.endsWith(fileOf(className)) ? path.substring(0, path.length() - fileOf(className).length()) : null;
    }

    private static String fileOf(String className)
    {
        return className + ".class";
    }

    private void moveEntryPaths(Renames since)
    {
        Map<String, String> moved = new HashMap<>();
        since.getClasses().forEach((oldName, newName) ->
        {
            String folder = folderOf(oldName);
            String path = entryPaths.remove(oldName);
            if (path != null)
            {
                moved.put(newName, folder != null ? folder + fileOf(newName) : path);
            }
        });
        entryPaths.putAll(moved);
    }

    private void moveEntries(Renames since)
    {
        moveEntryPaths(since);
        Map<String, ClassEntryModel> moved = new LinkedHashMap<>();
        Set<String> movedUserClasses = new HashSet<>();
        since.getClasses().forEach((oldName, newName) ->
        {
            ClassEntryModel entry = classEntries.remove(oldName);
            if (entry != null)
            {
                moved.put(newName, entry);
            }
            if (userClassNames.remove(oldName))
            {
                movedUserClasses.add(newName);
            }
        });
        classEntries.putAll(moved);
        userClassNames.addAll(movedUserClasses);
        changes.renamed(since);
        renamesSinceOpened = renamesSinceOpened.then(since);
    }

    /** Takes the names as they are for those of the source file, as once the project was written to one. */
    public void forgetRenames()
    {
        renames = Renames.NONE;
    }

    /**
     * Makes the project's user classes and resources exactly the given ones: classes with the same bytes are left alone, others are replaced, added or removed. Library classes stay.
     *
     * @param classBytes the class bytes, keyed by internal name
     * @param resourceBytes the resource bytes, keyed by path
     * @param untouched the internal names of further classes to leave as they are
     * @param restored what was renamed from the source file to the given classes
     * @throws IllegalStateException if any class or resource has no bytes or a class fails to parse, in which case nothing is replaced
     */
    public void replaceUserClasses(Map<String, byte[]> classBytes, Map<String, byte[]> resourceBytes, Set<String> untouched, Renames restored)
    {
        Renames since = betweenHeld(renames.reversed().then(restored), classBytes.keySet());
        Set<String> movedNames = new HashSet<>(since.getClasses().keySet());
        movedNames.addAll(since.getClasses().values());

        Map<String, ClassFile> replacements = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> given : classBytes.entrySet())
        {
            byte[] bytes = requireBytes(given.getValue(), "class", given.getKey());
            if (movedNames.contains(given.getKey()) || !holdsExactly(given.getKey(), bytes))
            {
                replacements.put(given.getKey(), parsed(given.getKey(), bytes));
            }
        }
        resourceBytes.forEach((path, bytes) -> requireBytes(bytes, "resource", path));

        since.getClasses().keySet().forEach(name -> classPool.remove(classEntries.get(name).getClassFile()));
        moveEntries(since);
        renames = restored;

        List<String> gone = new ArrayList<>(userClassNames);
        gone.removeAll(classBytes.keySet());
        gone.removeAll(untouched);
        removeClasses(gone);
        replacements.values().forEach(this::addClass);

        for (ResourceEntryModel resource : getAllResources())
        {
            if (!resourceBytes.containsKey(resource.getPath()))
            {
                removeResource(resource.getPath());
            }
        }
        resourceBytes.forEach((path, bytes) ->
        {
            ResourceEntryModel held = resources.get(path);
            if (held == null || !Arrays.equals(held.getData(), bytes))
            {
                addResource(new ResourceEntryModel(path, bytes));
            }
        });

        invalidateAllSources();
    }

    private Renames betweenHeld(Renames since, Set<String> givenNames)
    {
        Map<String, String> held = new LinkedHashMap<>(since.getClasses());
        held.entrySet().removeIf(renamed -> !userClassNames.contains(renamed.getKey()) || !givenNames.contains(renamed.getValue()));
        return new Renames(held, since.getMembers());
    }

    /**
     * Replaces one class's bytecode, or adds the class back when it is not in the project.
     *
     * @param internalName the class's internal name, with slashes
     * @param bytes the class file bytes
     * @throws IllegalStateException if the bytes fail to parse
     */
    public void replaceClass(String internalName, byte[] bytes)
    {
        addClass(parsed(internalName, bytes));
    }

    private boolean holdsExactly(String internalName, byte[] bytes)
    {
        ClassEntryModel entry = isUserClass(internalName) ? classEntries.get(internalName) : null;
        if (entry == null)
        {
            return false;
        }
        try
        {
            return entry.contentHash().equals(Hashes.of(bytes));
        }
        catch (IOException e)
        {
            return false;
        }
    }

    private static byte[] requireBytes(byte[] bytes, String kind, String name)
    {
        if (bytes == null)
        {
            throw new IllegalStateException("Failed to restore " + kind + " " + name + ": no bytes");
        }
        return bytes;
    }

    private static ClassFile parsed(String internalName, byte[] bytes)
    {
        try
        {
            return new ClassFile(new ByteArrayInputStream(bytes));
        }
        catch (IOException | RuntimeException e)
        {
            throw new IllegalStateException("Failed to restore class " + internalName + ": " + e.getMessage(), e);
        }
    }

    @Override
    public String toString()
    {
        int resCount = getResourceCount();
        if (resCount > 0)
        {
            return projectName + " (" + getClassCount() + " classes, " + resCount + " resources)";
        }
        return projectName + " (" + getClassCount() + " classes)";
    }
}
