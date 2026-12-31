package com.tonic.model;

import lombok.Getter;

import java.util.Map;

/** One Local History restore point: a labeled, timestamped manifest mapping each user class and resource to the content hash of its stored bytes. */
@Getter
public final class Snapshot
{

    /** What caused a snapshot, which gives its default label. */
    @Getter
    public enum Trigger
    {
        MANUAL("Checkpoint"),
        SAVE("Saved"),
        ADD("Add"),
        APPEND("Append"),
        RENAME("Rename"),
        DEAD_CODE("Remove Dead Members"),
        DEOBFUSCATE("Deobfuscate"),
        SCRIPT("Script Transform"),
        TRANSFORM("SSA Transform"),
        DECRYPT("Decrypt Strings"),
        PLUGIN("Plugin Edit"),
        RECOMPILE("Recompile"),
        RESTORE("Restore"),
        DELETE("Delete");

        private final String defaultLabel;

        Trigger(String defaultLabel)
        {
            this.defaultLabel = defaultLabel;
        }
    }

    private final String id;
    private final long timestampMs;
    private final String label;
    private final Trigger trigger;
    private final Map<String, String> classes;
    private final Map<String, String> resources;

    /** The content hash of what was renamed from the source file to the snapshot, or null when nothing was or an earlier version did not record it. */
    private final String renames;

    /**
     * Creates a snapshot record.
     *
     * @param id the snapshot's id
     * @param timestampMs when it was taken, in epoch milliseconds
     * @param label the label shown in the history panel
     * @param trigger what caused it
     * @param classes the content hash of each user class's bytes, keyed by internal name
     * @param resources the content hash of each resource's bytes, keyed by path
     * @param renames the content hash of what was renamed from the source file to it, or null for nothing
     */
    public Snapshot(String id, long timestampMs, String label, Trigger trigger, Map<String, String> classes, Map<String, String> resources, String renames)
    {
        this.id = id;
        this.timestampMs = timestampMs;
        this.label = label;
        this.trigger = trigger;
        this.classes = classes;
        this.resources = resources;
        this.renames = renames;
    }
}
