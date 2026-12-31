package com.tonic.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** An instruction of a method, given by its bytecode offset. */
@Getter
@EqualsAndHashCode
@RequiredArgsConstructor
public final class CodePlace
{
    private final MemberName method;
    private final int offset;

    /**
     * Follows the place through renames.
     *
     * @param renames what was renamed
     * @return the same instruction under the new names
     */
    public CodePlace after(Renames renames)
    {
        return new CodePlace(renames.memberAfter(method), offset);
    }

    @Override
    public String toString()
    {
        return method + " @" + offset;
    }
}
