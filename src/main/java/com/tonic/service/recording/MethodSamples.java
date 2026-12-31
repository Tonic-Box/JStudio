package com.tonic.service.recording;

import com.tonic.model.MemberName;
import lombok.Getter;

/** How many of the CPU samples were taken in a method. */
@Getter
public final class MethodSamples
{

    private final MemberName method;
    /** The samples taken in the method itself. */
    private long self;
    /** The samples taken in the method or in what it called. */
    private long total;

    MethodSamples(MemberName method)
    {
        this.method = method;
    }

    void add(boolean itself)
    {
        total++;
        if (itself)
        {
            self++;
        }
    }
}
