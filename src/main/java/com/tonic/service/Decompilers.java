package com.tonic.service;

import com.tonic.yabr.analysis.source.decompile.ClassDecompiler;
import com.tonic.yabr.analysis.source.decompile.DecompilerConfig;
import com.tonic.yabr.parser.ClassFile;

import java.util.function.BooleanSupplier;

/** Makes the decompilers behind the source the user reads and edits. */
public final class Decompilers
{

    private static final DecompilerConfig CONFIG = DecompilerConfig.builder().nestedClasses(true).build();

    private Decompilers()
    {
    }

    /**
     * Makes a decompiler that writes a class with the classes declared inside it, as a source file does.
     *
     * @param classFile the class, in the pool that holds the classes declared inside it
     * @return the decompiler
     */
    public static ClassDecompiler of(ClassFile classFile)
    {
        return new ClassDecompiler(classFile, CONFIG);
    }

    static ClassDecompiler of(ClassFile classFile, boolean withNested, BooleanSupplier cancelled)
    {
        return new ClassDecompiler(classFile, DecompilerConfig.builder().nestedClasses(withNested).cancelWhen(cancelled).build());
    }
}
