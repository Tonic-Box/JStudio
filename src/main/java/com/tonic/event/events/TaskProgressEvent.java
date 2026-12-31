package com.tonic.event.events;

import com.tonic.event.Event;
import lombok.Getter;

/** Posted while a background task runs and once when it ends, with the task as the source. */
@Getter
public class TaskProgressEvent extends Event
{

    private final String message;
    private final int current;

    /** How many items there are, or 0 while that is not known. */
    private final int total;
    private final boolean finished;
    private final Runnable cancel;

    /**
     * Creates the event.
     *
     * @param task the task
     * @param message what the task is doing
     * @param current how many items are done
     * @param total how many items there are, or 0 when not known
     * @param finished whether the task has ended
     * @param cancel asks the task to stop, or null when it cannot be stopped
     */
    public TaskProgressEvent(Object task, String message, int current, int total, boolean finished, Runnable cancel)
    {
        super(task);
        this.message = message;
        this.current = current;
        this.total = total;
        this.finished = finished;
        this.cancel = cancel;
    }
}
