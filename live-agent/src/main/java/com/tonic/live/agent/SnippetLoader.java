package com.tonic.live.agent;

import java.util.Map;

/** Defines the classes of one piece of code that was sent, on top of the class loader they are to see. */
final class SnippetLoader extends ClassLoader
{

    private final Map<String, byte[]> files;

    SnippetLoader(ClassLoader parent, Map<String, byte[]> files)
    {
        super(parent);
        this.files = files;
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException
    {
        byte[] file = files.get(name);
        if (file == null)
        {
            throw new ClassNotFoundException(name);
        }
        return defineClass(name, file, 0, file.length);
    }
}
