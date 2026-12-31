package com.tonic.service.history;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectDatabase;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.model.ResourceEntryModel;
import com.tonic.model.Snapshot;
import com.tonic.service.ConsoleLogService;
import lombok.AllArgsConstructor;

import javax.swing.SwingUtilities;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The local history of a project: snapshots of its classes and resources, held in memory and written to a zip beside the source file when the project is saved. */
public final class LocalHistory
{

    private static final int MAX_AUTOMATIC_SNAPSHOTS = 30;
    private static final String INDEX_ENTRY = "index.json";
    private static final String SAVED_ENTRY = "saved.json";
    private static final String BLOBS_DIR = "blobs";
    private static final String UNWRITTEN = "";
    private static final AtomicLong SEQUENCE = new AtomicLong();
    private static final Gson GSON = new Gson();

    private final ProjectModel project;
    private final Runnable onChange;
    private final Map<String, byte[]> pendingBlobs = new HashMap<>();
    private final Set<String> storedBlobs = new HashSet<>();

    private SavedRecord saved;
    private boolean storeUnreadable;

    /** The renames last put in a snapshot. */
    private StoredRenames storedRenames;

    /** What the store's file looked like when it was last read or written here. */
    private String storeState;
    /** The snapshots in the order they were taken. Several can have the same time. */
    private volatile List<Snapshot> snapshots = List.of();

    private LocalHistory(ProjectModel project, Runnable onChange)
    {
        this.project = project;
        this.onChange = onChange;
    }

    /**
     * Opens a project's history, reading the snapshots stored beside its source file. A project without a source file starts with none.
     *
     * @param project the project
     * @param onChange run on the event dispatch thread whenever the list of snapshots changes
     * @return the history
     */
    static LocalHistory open(ProjectModel project, Runnable onChange)
    {
        LocalHistory history = new LocalHistory(project, onChange);
        history.storeState = history.currentStoreState();
        history.loadStore();
        return history;
    }

    private String currentStoreState()
    {
        File storeFile = storeFile();
        return storeFile == null ? "" : storeFile.lastModified() + ":" + storeFile.length();
    }

    /**
     * Tells whether the history store was written by someone else since it was read, such as by the same project opened before.
     *
     * @return true if it was
     */
    public synchronized boolean isOutdated()
    {
        return !currentStoreState().equals(storeState);
    }

    private File storeFile()
    {
        File source = project.getSourceFile();
        return source == null ? null : new File(source.getAbsoluteFile().getParentFile(), ProjectDatabase.getProjectFileName(source) + ".history");
    }

    /**
     * Lists the snapshots newest first.
     *
     * @return a copy of the snapshots
     */
    public List<Snapshot> list()
    {
        List<Snapshot> copy = new ArrayList<>(snapshots);
        Collections.reverse(copy);
        return copy;
    }

    /**
     * Finds the edits last saved for the project's source file.
     *
     * @return the edits, or null when none were saved
     */
    public synchronized SavedEdits savedEdits()
    {
        if (saved != null && !saved.edited)
        {
            return null;
        }
        Snapshot state = saved == null ? newest() : withId(saved.snapshot);
        if (state == null)
        {
            return null;
        }
        boolean sourceChanged = saved == null
                ? project.getSourceFile().lastModified() > storeFile().lastModified()
                : !saved.source.equals(project.getSourceFingerprint());
        return new SavedEdits(state, sourceChanged);
    }

    /**
     * Records that the saved edits are not to be applied to the source file as it is now. The snapshots are kept.
     *
     * @throws IOException if the store cannot be written
     */
    public synchronized void leaveSavedEdits() throws IOException
    {
        writeStore(new SavedRecord(saved == null ? newest().getId() : saved.snapshot, project.getSourceFingerprint(), false));
    }

    /**
     * Captures the project's user classes and resources, dropping the oldest automatic snapshots beyond 30.
     *
     * @param label the name shown for the snapshot
     * @param trigger what caused it; manual snapshots are kept until they are deleted
     * @return the snapshot, or null when nothing changed since the newest snapshot, unless that is an automatic one and this a manual one
     */
    public synchronized Snapshot snapshot(String label, Snapshot.Trigger trigger)
    {
        Map<String, String> classHashes = classHashes();
        Map<String, String> resourceHashes = resourceHashes();

        Snapshot newest = newest();
        boolean named = newest == null || trigger == Snapshot.Trigger.MANUAL && newest.getTrigger() != Snapshot.Trigger.MANUAL;
        if (!named && newest.getClasses().equals(classHashes) && newest.getResources().equals(resourceHashes))
        {
            return null;
        }

        long now = System.currentTimeMillis();
        String id = Long.toString(now, 36) + "-" + Long.toString(SEQUENCE.incrementAndGet(), 36);
        Snapshot snapshot = new Snapshot(id, now, label, trigger, classHashes, resourceHashes, renamesHash());
        keepContents(snapshot);
        List<Snapshot> grown = new ArrayList<>(snapshots);
        grown.add(snapshot);
        snapshots = pruned(grown);
        if (trigger == Snapshot.Trigger.MANUAL)
        {
            project.setDirty(true);
        }
        SwingUtilities.invokeLater(onChange);
        return snapshot;
    }

    private String renamesHash()
    {
        Renames renames = project.getRenames();
        if (renames.isEmpty())
        {
            return null;
        }
        if (storedRenames == null || storedRenames.getRenames() != renames)
        {
            storedRenames = new StoredRenames(renames);
        }
        return storedRenames.getHash();
    }

    private Map<String, String> classHashes()
    {
        Map<String, String> hashes = new LinkedHashMap<>();
        for (ClassEntryModel entry : project.getUserClasses())
        {
            hashes.put(entry.getClassName(), hashOf(entry));
        }
        return hashes;
    }

    private static String hashOf(ClassEntryModel entry)
    {
        try
        {
            return entry.contentHash();
        }
        catch (IOException | RuntimeException e)
        {
            ConsoleLogService.getInstance().warn("History: " + entry.getClassName() + " cannot be written and is left out of the snapshot (" + e.getMessage() + ")");
            return UNWRITTEN;
        }
    }

    private Map<String, String> resourceHashes()
    {
        Map<String, String> hashes = new LinkedHashMap<>();
        for (ResourceEntryModel resource : project.getAllResources())
        {
            hashes.put(resource.getPath(), resource.getContentHash());
        }
        return hashes;
    }

    private void keepContents(Snapshot snapshot)
    {
        snapshot.getClasses().forEach((name, hash) ->
        {
            if (!hash.equals(UNWRITTEN) && !holds(hash))
            {
                pendingBlobs.put(hash, bytesOf(project.getClass(name)));
            }
        });
        for (ResourceEntryModel resource : project.getAllResources())
        {
            if (!holds(resource.getContentHash()))
            {
                pendingBlobs.put(resource.getContentHash(), resource.getData());
            }
        }
        if (snapshot.getRenames() != null && !holds(snapshot.getRenames()))
        {
            pendingBlobs.put(snapshot.getRenames(), storedRenames.getBytes());
        }
    }

    private static byte[] bytesOf(ClassEntryModel entry)
    {
        try
        {
            return entry.getClassFile().write();
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }

    private boolean holds(String hash)
    {
        return pendingBlobs.containsKey(hash) || storedBlobs.contains(hash);
    }

    private Snapshot newest()
    {
        return snapshots.isEmpty() ? null : snapshots.get(snapshots.size() - 1);
    }

    private Snapshot withId(String id)
    {
        return snapshots.stream().filter(snapshot -> snapshot.getId().equals(id)).findFirst().orElse(null);
    }

    private List<Snapshot> pruned(List<Snapshot> all)
    {
        List<Snapshot> automatic = all.stream()
                .filter(snapshot -> snapshot.getTrigger() != Snapshot.Trigger.MANUAL)
                .collect(Collectors.toList());
        if (automatic.size() <= MAX_AUTOMATIC_SNAPSHOTS)
        {
            return List.copyOf(all);
        }
        List<Snapshot> kept = new ArrayList<>(all);
        kept.removeAll(automatic.subList(0, automatic.size() - MAX_AUTOMATIC_SNAPSHOTS));
        pendingBlobs.keySet().retainAll(referencedBy(kept));
        return List.copyOf(kept);
    }

    private static Set<String> referencedBy(List<Snapshot> snapshots)
    {
        Set<String> hashes = new HashSet<>();
        for (Snapshot snapshot : snapshots)
        {
            hashes.addAll(snapshot.getClasses().values());
            hashes.addAll(snapshot.getResources().values());
            if (snapshot.getRenames() != null)
            {
                hashes.add(snapshot.getRenames());
            }
        }
        return hashes;
    }

    /**
     * Names the classes and resources that differ between a snapshot and the project as it is, including those only one of them has.
     *
     * @param snapshot the snapshot
     * @return the differences
     */
    public synchronized HistoryDifference differenceFrom(Snapshot snapshot)
    {
        return HistoryDifference.between(snapshot, classHashes(), resourceHashes());
    }

    /**
     * Writes the project as it is, with all snapshots, to the history store, as the edits to go on from when the source file is next opened.
     *
     * @throws IOException if the store cannot be written
     * @throws NullPointerException if the project has no source file to store it beside
     */
    public synchronized void save() throws IOException
    {
        if (!project.isEdited() && snapshots.isEmpty())
        {
            return;
        }
        project.getUserClasses().forEach(ClassEntryModel::forgetContentHash);
        Snapshot state = snapshot(Snapshot.Trigger.SAVE.getDefaultLabel(), Snapshot.Trigger.SAVE);
        writeStore(new SavedRecord((state != null ? state : newest()).getId(), project.getSourceFingerprint(), project.isEdited()));
    }

    private void writeStore(SavedRecord record) throws IOException
    {
        File storeFile = storeFile();
        if (storeUnreadable)
        {
            Files.move(storeFile.toPath(), storeFile.toPath().resolveSibling(storeFile.getName() + ".unreadable"), StandardCopyOption.REPLACE_EXISTING);
            storeUnreadable = false;
        }
        try (FileSystem store = openStore(true))
        {
            Files.createDirectories(store.getPath(BLOBS_DIR));
            for (Map.Entry<String, byte[]> blob : pendingBlobs.entrySet())
            {
                Files.write(store.getPath(BLOBS_DIR, blob.getKey()), blob.getValue());
            }
            Files.write(store.getPath(INDEX_ENTRY), GSON.toJson(snapshots).getBytes(StandardCharsets.UTF_8));
            Files.write(store.getPath(SAVED_ENTRY), GSON.toJson(record).getBytes(StandardCharsets.UTF_8));
            deleteUnreferencedBlobs(store);
        }
        storeState = currentStoreState();
        saved = record;
        storedBlobs.addAll(pendingBlobs.keySet());
        storedBlobs.retainAll(referencedBy(snapshots));
        pendingBlobs.clear();
    }

    private void deleteUnreferencedBlobs(FileSystem store) throws IOException
    {
        Set<String> referenced = referencedBy(snapshots);
        for (Path blob : blobsIn(store))
        {
            if (!referenced.contains(blob.getFileName().toString()))
            {
                Files.delete(blob);
            }
        }
    }

    private static List<Path> blobsIn(FileSystem store) throws IOException
    {
        Path directory = store.getPath(BLOBS_DIR);
        if (!Files.exists(directory))
        {
            return List.of();
        }
        try (Stream<Path> blobs = Files.list(directory))
        {
            return blobs.collect(Collectors.toList());
        }
    }

    /**
     * Makes the project's user classes and resources those of a snapshot. A class the snapshot could not hold is left as it is.
     *
     * @param snapshot the snapshot
     * @throws IOException if stored bytes are missing or cannot be read
     * @throws IllegalStateException if a stored class cannot be parsed; the project is then unchanged
     */
    public synchronized void restore(Snapshot snapshot) throws IOException
    {
        Set<String> hashes = referencedBy(List.of(snapshot));
        hashes.remove(UNWRITTEN);
        Map<String, byte[]> blobs = readBlobs(hashes);

        Map<String, byte[]> classes = new LinkedHashMap<>();
        Set<String> unwritten = new HashSet<>();
        snapshot.getClasses().forEach((name, hash) ->
        {
            if (hash.equals(UNWRITTEN))
            {
                unwritten.add(name);
            }
            else
            {
                classes.put(name, blobs.get(hash));
            }
        });
        Map<String, byte[]> resources = new LinkedHashMap<>();
        snapshot.getResources().forEach((path, hash) -> resources.put(path, blobs.get(hash)));

        Renames renames = snapshot.getRenames() == null ? Renames.NONE : StoredRenames.read(blobs.get(snapshot.getRenames()));

        project.replaceUserClasses(classes, resources, unwritten, renames);
    }

    /**
     * Makes one class of the project what it was in a snapshot, removing it when the snapshot does not have it.
     *
     * @param snapshot the snapshot
     * @param internalName the class's internal name, with slashes
     * @throws IOException if the stored bytes are missing or cannot be read
     * @throws IllegalStateException if the stored class cannot be parsed
     */
    public synchronized void restoreClass(Snapshot snapshot, String internalName) throws IOException
    {
        byte[] bytes = classBytes(snapshot, internalName);
        if (bytes == null)
        {
            project.removeClass(internalName);
            return;
        }
        project.replaceClass(internalName, bytes);
    }

    /**
     * Reads a class's bytes as they were in a snapshot.
     *
     * @param snapshot the snapshot
     * @param internalName the class's internal name, with slashes
     * @return the bytes, or null when the snapshot does not have the class
     * @throws IOException if the stored bytes are missing or cannot be read
     */
    public synchronized byte[] classBytes(Snapshot snapshot, String internalName) throws IOException
    {
        String hash = snapshot.getClasses().get(internalName);
        if (hash == null)
        {
            return null;
        }
        if (hash.equals(UNWRITTEN))
        {
            throw new IOException(internalName + " could not be written when the snapshot was taken");
        }
        return readBlobs(Set.of(hash)).get(hash);
    }

    /**
     * Deletes a snapshot, which is gone from disk once the project is saved.
     *
     * @param snapshot the snapshot, matched by id
     */
    public synchronized void delete(Snapshot snapshot)
    {
        if (takeBack(snapshot))
        {
            project.setDirty(true);
        }
    }

    /**
     * Takes back a snapshot made ahead of an edit that then changed nothing.
     *
     * @param snapshot the snapshot, matched by id
     * @return true if it was present
     */
    public synchronized boolean takeBack(Snapshot snapshot)
    {
        List<Snapshot> kept = snapshots.stream().filter(held -> !held.getId().equals(snapshot.getId())).collect(Collectors.toList());
        if (kept.size() == snapshots.size())
        {
            return false;
        }
        snapshots = List.copyOf(kept);
        SwingUtilities.invokeLater(onChange);
        return true;
    }

    private void loadStore()
    {
        File storeFile = storeFile();
        if (storeFile == null || !storeFile.exists())
        {
            return;
        }
        try (FileSystem store = openStore(false))
        {
            Path index = store.getPath(INDEX_ENTRY);
            if (!Files.exists(index))
            {
                return;
            }
            List<Snapshot> stored = GSON.fromJson(Files.readString(index), new TypeToken<List<Snapshot>>()
            {
            }.getType());
            Path record = store.getPath(SAVED_ENTRY);
            saved = Files.exists(record) ? GSON.fromJson(Files.readString(record), SavedRecord.class) : null;
            blobsIn(store).forEach(blob -> storedBlobs.add(blob.getFileName().toString()));
            snapshots = stored == null ? List.of() : List.copyOf(stored);
        }
        catch (IOException | JsonParseException e)
        {
            storeUnreadable = true;
            ConsoleLogService.getInstance().error("History: " + storeFile.getName() + " cannot be read and will be set aside on the next save: " + e.getMessage());
        }
    }

    private Map<String, byte[]> readBlobs(Set<String> hashes) throws IOException
    {
        Map<String, byte[]> found = new HashMap<>();
        List<String> onDisk = new ArrayList<>();
        for (String hash : hashes)
        {
            byte[] pending = pendingBlobs.get(hash);
            if (pending != null)
            {
                found.put(hash, pending);
            }
            else if (storedBlobs.contains(hash))
            {
                onDisk.add(hash);
            }
            else
            {
                throw new IOException("the history store has lost some of the snapshot's contents");
            }
        }
        if (!onDisk.isEmpty())
        {
            try (FileSystem store = openStore(false))
            {
                for (String hash : onDisk)
                {
                    found.put(hash, Files.readAllBytes(store.getPath(BLOBS_DIR, hash)));
                }
            }
        }
        return found;
    }

    private FileSystem openStore(boolean create) throws IOException
    {
        return FileSystems.newFileSystem(URI.create("jar:" + storeFile().toPath().toUri()), Map.of("create", String.valueOf(create)));
    }

    /** Which snapshot was saved, the fingerprint of the source file it was made on, and whether it holds edits. */
    @AllArgsConstructor
    private static final class SavedRecord
    {
        private final String snapshot;
        private final String source;
        private final boolean edited;
    }
}
