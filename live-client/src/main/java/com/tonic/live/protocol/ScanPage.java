package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Getter;

/** A page of value-scan results. */
@Getter
public final class ScanPage
{
    /** How many locations match in all. */
    private final int total;
    /** Why the walk that found them ended. */
    private final WalkEnd end;
    private final List<ScanLocation> locations;

    /**
     * Creates a page.
     *
     * @param total how many locations match in all
     * @param end why the walk that found them ended
     * @param locations the page's locations
     */
    public ScanPage(int total, WalkEnd end, List<ScanLocation> locations)
    {
        this.total = total;
        this.end = end;
        this.locations = locations;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.i32(total);
        end.write(to);
        to.list(locations, ScanLocation::write);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static ScanPage read(WireReader from) throws IOException
    {
        return new ScanPage(from.i32(), WalkEnd.read(from), from.list(ScanLocation::read));
    }
}
