package com.tonic.event.events;

import com.tonic.event.Event;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import lombok.Getter;

/** Posted after classes or resources of the open project were added, removed, renamed or changed. */
@Getter
public class ProjectChangedEvent extends Event
{

    private final ProjectModel project;
    private final ProjectChange change;

    /**
     * Creates the event.
     *
     * @param source the poster
     * @param project the changed project
     * @param change what was changed
     */
    public ProjectChangedEvent(Object source, ProjectModel project, ProjectChange change)
    {
        super(source);
        this.project = project;
        this.change = change;
    }
}
