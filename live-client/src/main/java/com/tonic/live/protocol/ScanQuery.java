package com.tonic.live.protocol;

import java.io.IOException;
import lombok.Builder;
import lombok.Getter;

/** What a first value scan looks for, and where. */
@Getter
@Builder
public final class ScanQuery
{
    /** One of the protocol's SCAN_ constants. */
    private final int valueType;
    /** One of the protocol's SCANKIND_ constants. */
    private final int scanKind;
    /** The value as typed, or the lower bound. */
    @Builder.Default
    private final String value = "";
    /** The upper bound as typed, for a range. */
    @Builder.Default
    private final String upperValue = "";
    /** The internal names of the classes whose static fields the walk starts from begin with this. */
    @Builder.Default
    private final String packagePrefix = "";
    /** Whether only fields that classes outside the platform declare are matched. */
    private final boolean userClassesOnly;
    /** The most objects to look at. */
    private final int maxVisited;
    /** The most matches to keep. */
    private final int maxMatches;
    /** How many matches the first page holds. */
    private final int pageSize;
    /** Whether the walk also starts from the objects the debugger parked. */
    private final boolean fromDropbox;
    /** Whether the walk starts from the parked objects alone. */
    private final boolean dropboxOnly;

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i32(valueType).i32(scanKind).string(value).string(upperValue).string(packagePrefix).bool(userClassesOnly).i32(maxVisited).i32(maxMatches).i32(pageSize).bool(fromDropbox).bool(dropboxOnly);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static ScanQuery read(WireReader from) throws IOException
    {
        return new ScanQuery(from.i32(), from.i32(), from.string(), from.string(), from.string(), from.bool(), from.i32(), from.i32(), from.i32(), from.bool(), from.bool());
    }
}
