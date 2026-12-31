package com.tonic.service.debug;

import com.tonic.model.CodePlace;
import com.tonic.model.ProjectModel;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** One activation on the call stack of a stopped program. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class DebugFrame
{
    /** The position on the stack, 0 for the innermost. */
    private final int index;
    private final CodePlace place;
    @Getter(AccessLevel.NONE)
    private final byte[] code;
    @Getter(AccessLevel.NONE)
    private final ProjectModel project;

    /**
     * Tells whether the project still has the code that runs, so that its lines can be looked up.
     *
     * @return false if the method was changed since, or is not of the project
     */
    public boolean isOfCurrentCode()
    {
        return ProjectCode.isCurrent(project, place.getMethod(), code);
    }
}
