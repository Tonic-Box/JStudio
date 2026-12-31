package com.tonic.model;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.source.ClassSource;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Makes the class pools projects are held in, which find the JDK's classes. */
public final class ClassPools
{

    private ClassPools()
    {
    }

    /**
     * Makes an empty pool that finds the classes of some libraries.
     *
     * @param files the jars and directories to look classes up in, the first one that has a class deciding
     * @return the pool, which holds the jars open until it is closed
     * @throws IOException if one of them cannot be read
     */
    public static ClassPool withLibraries(List<File> files) throws IOException
    {
        List<ClassSource> opened = new ArrayList<>();
        try
        {
            for (File file : files)
            {
                opened.add(open(file));
            }
        }
        catch (IOException e)
        {
            for (ClassSource source : opened)
            {
                source.close();
            }
            throw e;
        }
        ClassPool.Builder builder = ClassPool.builder();
        opened.forEach(builder::library);
        return builder.build();
    }

    private static ClassSource open(File file) throws IOException
    {
        if (!file.exists())
        {
            throw new IOException("The library " + file.getPath() + " was not found");
        }
        try
        {
            return file.isDirectory() ? ClassSource.directory(file.toPath()) : ClassSource.jar(file.toPath());
        }
        catch (IOException e)
        {
            throw new IOException("The library " + file.getPath() + " cannot be read: " + e.getMessage(), e);
        }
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
        ClassPool pool = classFile.getClassPool() != null ? classFile.getClassPool().overlay() : new ClassPool();
        pool.loadClass(classFile.write());
        return pool;
    }
}
