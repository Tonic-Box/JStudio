package com.tonic.service.live.trace;

import com.tonic.live.protocol.CallEnd;
import com.tonic.live.protocol.CallStart;
import com.tonic.model.MemberName;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/** What is known about a call of a traced method. Two are equal if they are about the same call. */
@Getter
@AllArgsConstructor(access = AccessLevel.PACKAGE)
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public final class TracedCall
{
    @EqualsAndHashCode.Include
    private final long number;
    private final CallStart start;
    /** How the call ended, or null while it goes on. */
    private final CallEnd end;

    /**
     * Names the method.
     *
     * @return its name in the JVM
     */
    public MemberName getMethod()
    {
        return new MemberName(start.getClassName().replace('.', '/'), start.getMethodName(), start.getDescriptor());
    }
}
