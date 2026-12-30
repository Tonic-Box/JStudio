package com.tonic.ui.live;

import com.tonic.yabr.analysis.source.parser.JavaParser;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.ui.editor.source.SourceMembers;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Finds the methods whose code changed between two revisions of a class's source, keyed by name plus descriptor; reformatting alone is not a change. */
public final class MethodBodyDiff
{

    private MethodBodyDiff()
    {
    }

    /**
     * Returns the name plus descriptor keys of the primary type's methods present in both revisions whose code differs. Constructors differ too when what the class initializes in each of them does, and so does the static initializer.
     *
     * @param baseline the source before the edit, such as the original decompilation
     * @param edited the source the user just compiled
     * @param classPool the project's class pool, used to resolve reference types in signatures; may be null
     * @param ownerClass the internal name of the class being patched
     * @return the keys of changed methods; empty if either source is null, nothing comparable changed, or parsing fails
     */
    public static Set<String> changedMethods(String baseline, String edited, ClassPool classPool, String ownerClass)
    {
        return changes(baseline, edited, classPool, ownerClass).getOrDefault(ownerClass, Set.of());
    }

    /**
     * Finds the changed methods of the primary type and of the member classes the source declares inside it.
     *
     * @param baseline the source before the edit, such as the original decompilation
     * @param edited the source the user just compiled
     * @param classPool the project's class pool, used to resolve reference types in signatures; may be null
     * @param ownerClass the internal name of the class being patched
     * @return the keys of changed methods by the internal name of their class, with no entry for a class without one; empty if either source is null, nothing comparable changed, or parsing fails
     */
    public static Map<String, Set<String>> changes(String baseline, String edited, ClassPool classPool, String ownerClass)
    {
        SourceMembers before = members(baseline, classPool, ownerClass);
        SourceMembers after = members(edited, classPool, ownerClass);
        Map<String, Set<String>> changes = new HashMap<>();
        for (String className : after.getClassNames())
        {
            Map<String, SourceMembers.Member> old = before.of(className);
            Set<String> changed = new HashSet<>();
            after.of(className).forEach((key, member) ->
            {
                if (old.containsKey(key) && !old.get(key).getCode().equals(member.getCode()))
                {
                    changed.add(key);
                }
            });
            if (!changed.isEmpty())
            {
                changes.put(className, changed);
            }
        }
        return changes;
    }

    /**
     * Returns the keys of the methods and constructors present in only one of the two revisions, which a live redefine cannot apply.
     *
     * @param baseline the source before the edit, such as the original decompilation
     * @param edited the source the user just compiled
     * @param classPool the project's class pool, used to resolve reference types in signatures; may be null
     * @param ownerClass the internal name of the class being patched
     * @return the name plus descriptor keys of added and removed methods, those of a member class behind its name and a dot; empty if either source is null or fails to parse
     */
    public static Set<String> addedOrRemovedMethods(String baseline, String edited, ClassPool classPool, String ownerClass)
    {
        SourceMembers before = members(baseline, classPool, ownerClass);
        SourceMembers after = members(edited, classPool, ownerClass);
        if (before.getClassNames().isEmpty() || after.getClassNames().isEmpty())
        {
            return Set.of();
        }
        Set<String> old = keys(before, ownerClass);
        Set<String> now = keys(after, ownerClass);
        Set<String> changed = new TreeSet<>(old);
        changed.addAll(now);
        old.retainAll(now);
        changed.removeAll(old);
        return changed;
    }

    private static Set<String> keys(SourceMembers members, String ownerClass)
    {
        Set<String> keys = new HashSet<>();
        for (String className : members.getClassNames())
        {
            members.of(className).keySet().forEach(key -> keys.add(className.equals(ownerClass) ? key : className + '.' + key));
        }
        return keys;
    }

    private static SourceMembers members(String source, ClassPool classPool, String ownerClass)
    {
        if (source == null)
        {
            return SourceMembers.NONE;
        }
        try
        {
            return SourceMembers.of(JavaParser.create().parse(source), classPool, ownerClass);
        }
        catch (RuntimeException parseFailure)
        {
            return SourceMembers.NONE;
        }
    }
}
