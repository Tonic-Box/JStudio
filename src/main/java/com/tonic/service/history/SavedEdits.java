package com.tonic.service.history;

import com.tonic.model.Snapshot;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The edits last saved for a source file, and whether that file is still the one they were made on. */
@Getter
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class SavedEdits
{

    /** The project as it was saved. */
    private final Snapshot snapshot;

    /** Whether the source file was replaced or rebuilt after the edits were saved. */
    private final boolean sourceChanged;
}
