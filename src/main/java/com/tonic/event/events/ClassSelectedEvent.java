package com.tonic.event.events;

import com.tonic.event.Event;
import com.tonic.model.ClassEntryModel;
import lombok.Getter;

/** Posted to open a class, optionally at a line. */
@Getter
public class ClassSelectedEvent extends Event
{

    private final ClassEntryModel classEntry;
    private final int highlightLine;

    /**
     * Creates the event for a class as a whole.
     *
     * @param source the poster
     * @param classEntry the class to open
     */
    public ClassSelectedEvent(Object source, ClassEntryModel classEntry)
    {
        super(source);
        this.classEntry = classEntry;
        this.highlightLine = -1;
    }

    /**
     * Creates the event for a line of a class.
     *
     * @param source the poster
     * @param classEntry the class to open
     * @param highlightLine the 1-based line to highlight, or 0 or less for none
     */
    public ClassSelectedEvent(Object source, ClassEntryModel classEntry, int highlightLine)
    {
        super(source);
        this.classEntry = classEntry;
        this.highlightLine = highlightLine;
    }
}
