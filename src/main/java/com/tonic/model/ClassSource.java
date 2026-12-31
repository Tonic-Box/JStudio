package com.tonic.model;

import com.tonic.yabr.analysis.source.decompile.DecompileResult;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** The source of a class, which holds the classes declared inside it as well. */
@Getter
@AllArgsConstructor
public final class ClassSource
{

    private final String text;

    /** Where the text has what of the class. */
    private final MemberLines lines;

    /**
     * Takes over what the decompiler wrote.
     *
     * @param result the decompiler's result
     * @return the source
     */
    public static ClassSource of(DecompileResult result)
    {
        return new ClassSource(result.getSource(), MemberLines.of(result));
    }
}
