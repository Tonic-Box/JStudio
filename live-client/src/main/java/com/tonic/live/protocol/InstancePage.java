package com.tonic.live.protocol;

import java.io.IOException;
import java.util.List;
import lombok.Getter;

/** The instances of a class that were found in the target's heap. */
@Getter
public final class InstancePage
{
    private final List<LiveInstance> instances;
    /** Why the walk that found them ended. */
    private final WalkEnd end;

    /**
     * Creates a page.
     *
     * @param instances the instances
     * @param end why the walk that found them ended
     */
    public InstancePage(List<LiveInstance> instances, WalkEnd end)
    {
        this.instances = instances;
        this.end = end;
    }

    /**
     * Writes the values in the order read expects them.
     *
     * @param to receives them
     */
    public void write(WireWriter to)
    {
        to.list(instances, LiveInstance::write);
        end.write(to);
    }

    /**
     * Reads what write wrote.
     *
     * @param from holds it
     * @return the values
     * @throws IOException if the message ends too early
     */
    public static InstancePage read(WireReader from) throws IOException
    {
        return new InstancePage(from.list(LiveInstance::read), WalkEnd.read(from));
    }
}
