package com.tonic.service;

import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.util.AccessFlags;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InvokeInsn;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** What the classes of a project extend, implement and override, as they are when this is created. Classes of the JDK and of libraries are known where project classes build on them. */
public final class TypeRelations
{

    private final ClassPool pool;
    private final Set<String> userClasses;
    private final Map<String, List<String>> subtypes = new HashMap<>();

    /**
     * Reads the relations of a project's classes.
     *
     * @param project the project
     */
    public TypeRelations(ProjectModel project)
    {
        pool = project.getClassPool();
        userClasses = project.getUserClassNames();
        Set<String> read = new HashSet<>(userClasses);
        Deque<String> pending = new ArrayDeque<>(userClasses);
        while (!pending.isEmpty())
        {
            String className = pending.poll();
            for (String supertype : getSupertypes(className))
            {
                subtypes.computeIfAbsent(supertype, name -> new ArrayList<>()).add(className);
                if (read.add(supertype))
                {
                    pending.add(supertype);
                }
            }
        }
        subtypes.values().forEach(names -> names.sort(String.CASE_INSENSITIVE_ORDER));
    }

    /**
     * Names what a class extends and implements itself.
     *
     * @param className the internal name of the class
     * @return the superclass, which an interface does not have, and the interfaces after it
     */
    public List<String> getSupertypes(String className)
    {
        ClassFile classFile = pool.get(className);
        if (classFile == null)
        {
            return List.of();
        }

        List<String> supertypes = new ArrayList<>();
        String superclass = classFile.getSuperClassName();
        if (superclass != null && !superclass.isEmpty() && !AccessFlags.isInterface(classFile.getAccess()))
        {
            supertypes.add(superclass);
        }
        supertypes.addAll(classFile.getInterfaceNames());
        return supertypes;
    }

    /**
     * Names the classes that extend or implement a class themselves: those of the project, and those outside it that project classes build on.
     *
     * @param className the internal name of the class
     * @return their internal names in alphabetical order
     */
    public List<String> getSubtypes(String className)
    {
        return subtypes.getOrDefault(className, List.of());
    }

    /**
     * Names everything a class extends and implements, however far up.
     *
     * @param className the internal name of the class
     * @return the nearest first
     */
    public Set<String> getAllSupertypes(String className)
    {
        return reachable(className, this::getSupertypes);
    }

    /**
     * Names the classes that extend or implement a class, however far down: those of the project, and those outside it that project classes build on.
     *
     * @param className the internal name of the class
     * @return the nearest first
     */
    public Set<String> getAllSubtypes(String className)
    {
        return reachable(className, this::getSubtypes);
    }

    private static Set<String> reachable(String start, Function<String, List<String>> next)
    {
        Set<String> found = new LinkedHashSet<>();
        Deque<String> pending = new ArrayDeque<>(next.apply(start));
        while (!pending.isEmpty())
        {
            String name = pending.poll();
            if (!name.equals(start) && found.add(name))
            {
                pending.addAll(next.apply(name));
            }
        }
        return found;
    }

    /**
     * Finds the methods a method overrides or implements.
     *
     * @param method the method
     * @return the nearest first, also those of the JDK and of libraries
     */
    public List<MemberName> getOverridden(MemberName method)
    {
        MethodEntry declared = find(method.getOwner(), method.getName(), method.getDescriptor());
        if (declared == null || !takesPart(declared))
        {
            return List.of();
        }

        Set<String> descriptors = new LinkedHashSet<>();
        descriptors.add(method.getDescriptor());
        for (MethodEntry other : pool.get(method.getOwner()).getMethods())
        {
            if (AccessFlags.isBridge(other.getAccess()) && other.getName().equals(method.getName()) && method.getDescriptor().equals(bridgedDescriptor(other)))
            {
                descriptors.add(other.getDesc());
            }
        }

        Set<MemberName> overridden = new LinkedHashSet<>();
        for (String supertype : getAllSupertypes(method.getOwner()))
        {
            for (String descriptor : descriptors)
            {
                MethodEntry candidate = find(supertype, method.getName(), descriptor);
                if (candidate != null && overrides(declared, candidate))
                {
                    overridden.add(nameOf(written(candidate)));
                }
            }
        }
        return List.copyOf(overridden);
    }

    /**
     * Finds the project's methods that run in place of a method when it is called on one of its class's subtypes. For a method of an interface that includes those a class inherits from a superclass that does not implement the interface.
     *
     * @param method the method
     * @return the methods, those of the nearest subtypes first
     */
    public List<MemberName> getOverriding(MemberName method)
    {
        Set<MemberName> overriding = new LinkedHashSet<>();
        Set<MemberName> asked = new HashSet<>();
        Deque<MemberName> pending = new ArrayDeque<>();
        pending.add(method);
        while (!pending.isEmpty())
        {
            MemberName base = pending.poll();
            MethodEntry overridden = asked.add(base) ? find(base.getOwner(), base.getName(), base.getDescriptor()) : null;
            if (overridden == null || !takesPart(overridden))
            {
                continue;
            }

            Set<String> below = getAllSubtypes(base.getOwner());
            for (String subtype : below)
            {
                MethodEntry found = userClasses.contains(subtype) ? selected(subtype, base, below) : null;
                if (found == null || !overrides(found, overridden))
                {
                    continue;
                }
                MemberName written = nameOf(written(found));
                overriding.add(written);
                if (!written.getDescriptor().equals(base.getDescriptor()))
                {
                    pending.add(written);
                }
            }
        }
        overriding.remove(method);
        return List.copyOf(overriding);
    }

    /** Finds the method a subtype has of its own, or inherits from a superclass that is no subtype itself. */
    private MethodEntry selected(String subtype, MemberName base, Set<String> below)
    {
        MethodEntry own = find(subtype, base.getName(), base.getDescriptor());
        Set<String> seen = new HashSet<>();
        for (String type = superclassOf(subtype); own == null && type != null && seen.add(type); type = superclassOf(type))
        {
            if (!userClasses.contains(type) || below.contains(type) || type.equals(base.getOwner()))
            {
                return null;
            }
            own = find(type, base.getName(), base.getDescriptor());
        }
        return own;
    }

    private String superclassOf(String className)
    {
        ClassFile classFile = pool.get(className);
        return classFile == null || AccessFlags.isInterface(classFile.getAccess()) ? null : classFile.getSuperClassName();
    }

    private MethodEntry find(String owner, String name, String descriptor)
    {
        ClassFile classFile = pool.get(owner);
        return classFile == null ? null : classFile.getMethod(name, descriptor);
    }

    private static boolean takesPart(MethodEntry method)
    {
        return !method.getName().startsWith("<") && !AccessFlags.isStatic(method.getAccess()) && !AccessFlags.isPrivate(method.getAccess());
    }

    private static boolean overrides(MethodEntry overriding, MethodEntry overridden)
    {
        if (!takesPart(overriding) || !takesPart(overridden))
        {
            return false;
        }
        int access = overridden.getAccess();
        return AccessFlags.isPublic(access) || AccessFlags.isProtected(access) || packageOf(overriding).equals(packageOf(overridden));
    }

    private static String packageOf(MethodEntry method)
    {
        String owner = method.getOwnerName();
        return owner.substring(0, owner.lastIndexOf('/') + 1);
    }

    /** Follows a method the compiler added for a generic type to the one that is in the source. */
    private MethodEntry written(MethodEntry method)
    {
        String bridged = AccessFlags.isBridge(method.getAccess()) ? bridgedDescriptor(method) : null;
        MethodEntry target = bridged == null ? null : find(method.getOwnerName(), method.getName(), bridged);
        return target == null ? method : target;
    }

    private static String bridgedDescriptor(MethodEntry bridge)
    {
        if (bridge.getCodeAttribute() == null)
        {
            return null;
        }
        for (Instruction instruction : new CodeWriter(bridge).getInstructionList())
        {
            if (instruction instanceof InvokeInsn)
            {
                InvokeInsn call = (InvokeInsn) instruction;
                return call.getMethodName().equals(bridge.getName()) && call.getOwnerClass().equals(bridge.getOwnerName()) ? call.getMethodDescriptor() : null;
            }
        }
        return null;
    }

    private static MemberName nameOf(MethodEntry method)
    {
        return new MemberName(method.getOwnerName(), method.getName(), method.getDesc());
    }
}
