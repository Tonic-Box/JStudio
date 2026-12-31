package com.tonic.model;

import com.google.gson.annotations.SerializedName;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

/** A user comment attached to a class, member or line. */
@Getter
@Setter
public class Comment
{

    /** Where a comment is placed relative to the code. */
    public enum Type
    {
        LINE,
        BLOCK,
        PRE_METHOD,
        POST_METHOD,
        CLASS
    }

    private String id;
    @SerializedName("class")
    private String className;
    /** The line it was last shown at, or -1 for none. */
    @SerializedName("line")
    private int lineNumber;

    /** Where the line is told by a member, or null where only its number is known. */
    private LineAnchor anchor;
    private String text;
    private Type type;
    private long timestamp;

    /** Creates an empty line comment with a fresh id and the current time. */
    public Comment()
    {
        this.id = UUID.randomUUID().toString();
        this.lineNumber = -1;
        this.type = Type.LINE;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Creates a line comment.
     *
     * @param className the class's internal name, with slashes
     * @param lineNumber the source line, or -1 for none
     * @param text the comment text
     */
    public Comment(String className, int lineNumber, String text)
    {
        this();
        this.className = className;
        this.lineNumber = lineNumber;
        this.text = text;
    }

    /**
     * Replaces the text and updates the timestamp.
     *
     * @param text the new text
     */
    public void setText(String text)
    {
        this.text = text;
        this.timestamp = System.currentTimeMillis();
    }

    /**
     * Finds the line the comment is at in a source of its class.
     *
     * @param lines where the source has what of the class
     * @return the line, counted from 1, or 0 or less for a comment on the whole class
     */
    public int lineIn(MemberLines lines)
    {
        int found = anchor == null ? 0 : anchor.lineIn(className, lines);
        return found > 0 ? found : lineNumber;
    }

    void follow(Renames renames)
    {
        className = renames.classAfter(className);
        anchor = anchor == null ? null : anchor.after(renames);
    }

    /**
     * Builds the location key: the class, empty when unset, then #member and :line when set.
     *
     * @return the location key
     */
    public String getLocationKey()
    {
        StringBuilder key = new StringBuilder(className != null ? className : "");
        if (anchor != null && anchor.getName() != null)
        {
            key.append("#").append(anchor.getName());
        }
        if (lineNumber >= 0)
        {
            key.append(":").append(lineNumber);
        }
        return key.toString();
    }

    @Override
    public String toString()
    {
        String shown = text != null ? text : "";
        return getLocationKey() + " - " + (shown.length() > 50 ? shown.substring(0, 47) + "..." : shown);
    }
}
