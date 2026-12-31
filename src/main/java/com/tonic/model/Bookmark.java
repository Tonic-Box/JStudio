package com.tonic.model;

import com.google.gson.annotations.SerializedName;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

/** A user's bookmark on a class, which may have one of ten quick slots. */
@Getter
@Setter
public class Bookmark
{

    public static final int NO_SLOT = -1;
    public static final int SLOTS = 10;

    private String id;
    private String name;
    @SerializedName("class")
    private String className;
    private int slot;
    private long timestamp;

    /** Creates an unnamed, unslotted bookmark with a fresh id and the current time. */
    public Bookmark()
    {
        this.id = UUID.randomUUID().toString();
        this.slot = NO_SLOT;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Creates a bookmark on a class.
     *
     * @param className the class's internal name, with slashes
     * @param name the user's label, or null to fall back to the location
     */
    public Bookmark(String className, String name)
    {
        this();
        this.className = className;
        this.name = name;
    }

    /**
     * Reports whether the bookmark is bound to a quick slot.
     *
     * @return true if the slot is between 0 and 9
     */
    public boolean hasSlot()
    {
        return slot >= 0 && slot < SLOTS;
    }

    /**
     * The name shown in lists.
     *
     * @return the user's label, or else the simple class name, empty when unset
     */
    public String getDisplayName()
    {
        if (name != null && !name.isEmpty())
        {
            return name;
        }
        return className == null ? "" : className.substring(className.lastIndexOf('/') + 1);
    }

    @Override
    public String toString()
    {
        String prefix = hasSlot() ? "[" + slot + "] " : "";
        return prefix + getDisplayName();
    }
}
