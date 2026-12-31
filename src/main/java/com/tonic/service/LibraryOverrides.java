package com.tonic.service;

import com.tonic.model.ProjectModel;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Answers whether a project method overrides or implements a method declared by a class of the JDK or of the project's libraries. */
public final class LibraryOverrides
{

    private final ClassPool pool;
    private final Set<String> userClasses;
    private final Map<String, Signatures> cache = new HashMap<>();

    /**
     * Creates the lookup over a project's user classes.
     *
     * @param project the project
     */
    public LibraryOverrides(ProjectModel project)
    {
        this.pool = project.getClassPool();
        this.userClasses = project.getUserClassNames();
    }

    /**
     * Tells whether a method overrides or implements one declared outside the project; constructors and static initializers never do.
     *
     * @param owner the declaring class's internal name, with slashes
     * @param name the method's name
     * @param descriptor the method's descriptor
     * @return true where a library supertype declares the method, or where a supertype cannot be found
     */
    public boolean overridesLibrary(String owner, String name, String descriptor)
    {
        if (name.equals("<init>") || name.equals("<clinit>"))
        {
            return false;
        }
        Signatures signatures = cache.computeIfAbsent(owner, this::collect);
        return signatures.incomplete || signatures.names.contains(name + descriptor);
    }

    private Signatures collect(String owner)
    {
        Signatures signatures = new Signatures();
        Set<String> visited = new HashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.push(owner);
        while (!pending.isEmpty())
        {
            String type = pending.pop();
            if (!visited.add(type))
            {
                continue;
            }
            ClassFile classFile = pool.get(type);
            if (classFile == null)
            {
                signatures.incomplete = true;
                continue;
            }
            if (!userClasses.contains(type))
            {
                for (MethodEntry method : classFile.getMethods())
                {
                    signatures.names.add(method.getName() + method.getDesc());
                }
            }
            if (classFile.getSuperClassName() != null && !classFile.getSuperClassName().isEmpty())
            {
                pending.push(classFile.getSuperClassName());
            }
            classFile.getInterfaceNames().forEach(pending::push);
        }
        return signatures;
    }

    private static final class Signatures
    {
        private final Set<String> names = new HashSet<>();
        private boolean incomplete;
    }
}
