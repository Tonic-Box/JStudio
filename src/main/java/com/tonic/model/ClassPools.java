package com.tonic.model;

import com.tonic.util.Settings;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;

import java.io.IOException;

/** Makes the class pools projects are held in. */
public final class ClassPools
{

    private ClassPools()
    {
    }

    /**
     * Makes an empty pool that finds the JDK's classes unless the user's settings say not to.
     *
     * @return the pool
     */
    public static ClassPool create()
    {
        return Settings.getInstance().isLoadJdkClassesEnabled()
                ? new ClassPool()
                : ClassPool.builder().withoutPlatform().build();
    }

    /**
     * Makes a pool whose only application class is a copy of one of the project, which stays where it is. The
     * other classes of the project are found through it.
     *
     * @param classFile the class to copy
     * @return the pool
     * @throws IOException if the class cannot be written
     */
    public static ClassPool withCopyOf(ClassFile classFile) throws IOException
    {
        ClassPool pool = classFile.getClassPool() != null ? classFile.getClassPool().overlay() : create();
        pool.loadClass(classFile.write());
        return pool;
    }
}
