package com.tonic.service.live;

import com.tonic.yabr.analysis.MethodGrafter;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.AccessFlags;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.Set;

/** Builds the bytecode for a live patch, which HotSpot accepts only when the member set matches the running class. */
final class LivePatch
{

    private LivePatch()
    {
    }

    /**
     * Grafts the edited method bodies onto a running class's bytes.
     *
     * @param runningBytes the running class's bytes
     * @param edited the recompiled class, source of the new method bodies
     * @param changedMethods name plus descriptor keys of the methods to graft
     * @return the running class bytes with the edited bodies spliced in
     * @throws IllegalStateException if a key is missing from the running or the edited class, naming each such key
     * @throws IOException if the class cannot be read or written
     */
    static byte[] graftOnto(byte[] runningBytes, ClassFile edited, Set<String> changedMethods) throws IOException
    {
        ClassFile running = new ClassFile(new ByteArrayInputStream(runningBytes));

        Set<String> missing = new LinkedHashSet<>();
        for (String key : changedMethods)
        {
            if (findMethod(edited, key) == null || findMethod(running, key) == null)
            {
                missing.add(key);
            }
        }
        Set<String> added = minus(syntheticKeys(edited), methodKeys(running));
        if (!added.isEmpty())
        {
            throw new IllegalStateException("a class that runs cannot get new methods, and the code of the lambdas in the changed methods needs these: " + added);
        }
        if (!missing.isEmpty())
        {
            throw new IllegalStateException("only the bodies of methods the running class already has can be changed; these changed methods are missing from the running or the recompiled class: " + missing);
        }
        for (String key : changedMethods)
        {
            MethodGrafter.replaceMethodBody(edited, findMethod(edited, key), running, findMethod(running, key));
        }
        running.rebuild();
        return running.write();
    }

    /**
     * Returns the edited class's bytes if its methods and fields match the running class's.
     *
     * @param runningBytes the running class's bytes
     * @param edited the edited class
     * @return the edited class's bytes
     * @throws IllegalStateException if the edit adds or removes a method or field, with a message listing them
     * @throws IOException if a class cannot be read or written
     */
    static byte[] validateAgainst(byte[] runningBytes, ClassFile edited) throws IOException
    {
        ClassFile running = new ClassFile(new ByteArrayInputStream(runningBytes));

        Set<String> runningMethods = methodKeys(running);
        Set<String> editedMethods = methodKeys(edited);
        Set<String> runningFields = fieldKeys(running);
        Set<String> editedFields = fieldKeys(edited);
        if (!runningMethods.equals(editedMethods) || !runningFields.equals(editedFields))
        {
            throw new IllegalStateException(describeMismatch(runningMethods, editedMethods, runningFields, editedFields));
        }
        return edited.write();
    }

    private static MethodEntry findMethod(ClassFile classFile, String key)
    {
        for (MethodEntry method : classFile.getMethods())
        {
            if ((method.getName() + method.getDesc()).equals(key))
            {
                return method;
            }
        }
        return null;
    }

    private static Set<String> methodKeys(ClassFile classFile)
    {
        Set<String> keys = new LinkedHashSet<>();
        for (MethodEntry method : classFile.getMethods())
        {
            keys.add(method.getName() + method.getDesc());
        }
        return keys;
    }

    private static Set<String> syntheticKeys(ClassFile classFile)
    {
        Set<String> keys = methodKeys(classFile);
        classFile.getMethods().stream().filter(method -> !AccessFlags.isSynthetic(method.getAccess()))
                .forEach(method -> keys.remove(method.getName() + method.getDesc()));
        return keys;
    }

    private static Set<String> fieldKeys(ClassFile classFile)
    {
        Set<String> keys = new LinkedHashSet<>();
        for (FieldEntry field : classFile.getFields())
        {
            keys.add(field.getName() + " " + field.getDesc());
        }
        return keys;
    }

    private static String describeMismatch(Set<String> runningMethods, Set<String> editedMethods, Set<String> runningFields, Set<String> editedFields)
    {
        StringBuilder sb = new StringBuilder("the class has other methods or fields than the one that runs, and only the bodies of methods can be changed while a class runs. Compiling decompiled source can change the methods the compiler makes; editing the bytecode avoids that.");
        appendDiff(sb, "Added methods", minus(editedMethods, runningMethods));
        appendDiff(sb, "Removed methods", minus(runningMethods, editedMethods));
        appendDiff(sb, "Added fields", minus(editedFields, runningFields));
        appendDiff(sb, "Removed fields", minus(runningFields, editedFields));
        return sb.toString();
    }

    private static void appendDiff(StringBuilder sb, String label, Set<String> values)
    {
        if (!values.isEmpty())
        {
            sb.append(' ').append(label).append(": ").append(values).append('.');
        }
    }

    private static Set<String> minus(Set<String> a, Set<String> b)
    {
        Set<String> result = new LinkedHashSet<>(a);
        result.removeAll(b);
        return result;
    }
}
