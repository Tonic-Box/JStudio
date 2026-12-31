package com.tonic.service.vm.testgen;

import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.InnerClassesAttribute;
import com.tonic.yabr.parser.attribute.table.InnerClassEntry;
import com.tonic.yabr.type.AccessFlags;
import javax.lang.model.SourceVersion;

/** Names classes the way Java source in one package does, and refuses what such source cannot use. */
final class SourceNames
{

    private static final String JAVA_LANG = "java/lang";

    private final ClassPool pool;
    private final String sourcePackage;

    /** The package is given as in internal names, with slashes, and empty for the default package. */
    SourceNames(ClassPool pool, String sourcePackage)
    {
        this.pool = pool;
        this.sourcePackage = sourcePackage;
    }

    static String packageOf(String internalName)
    {
        int lastSlash = internalName.lastIndexOf('/');
        return lastSlash < 0 ? "" : internalName.substring(0, lastSlash);
    }

    /** Throws an IllegalArgumentException that says why when the source cannot name the class. */
    String nameOf(String internalName)
    {
        InnerClassEntry nested = findNested(internalName);
        String name = nested == null ? nameOfTopLevel(internalName) : nameOfNested(nested, internalName);
        if (!SourceVersion.isName(name))
        {
            throw new IllegalArgumentException(name + " is not a name in Java source");
        }
        return name;
    }

    private String nameOfTopLevel(String internalName)
    {
        String ownPackage = packageOf(internalName);
        ClassFile type = pool.get(internalName);
        if (type != null)
        {
            requireVisible(internalName, type.getAccess(), internalName);
        }
        if (ownPackage.isEmpty() && !sourcePackage.isEmpty())
        {
            throw new IllegalArgumentException(internalName + " is in the default package, which other packages cannot use");
        }
        boolean isShort = ownPackage.equals(sourcePackage) || ownPackage.equals(JAVA_LANG);
        return isShort ? internalName.substring(internalName.lastIndexOf('/') + 1) : internalName.replace('/', '.');
    }

    private String nameOfNested(InnerClassEntry nested, String internalName)
    {
        if (nested.getOuterClassInfoIndex() == 0 || nested.getInnerNameIndex() == 0)
        {
            throw new IllegalArgumentException(simple(internalName) + " is an anonymous or local class, which other source cannot use");
        }
        requireVisible(internalName, nested.getInnerClassAccessFlags(), internalName);
        return nameOf(pool.get(internalName).getConstPool().getClassName(nested.getOuterClassInfoIndex())) + "." + nested.getInnerName();
    }

    private InnerClassEntry findNested(String internalName)
    {
        ClassFile type = pool.get(internalName);
        if (type == null)
        {
            return null;
        }
        return type.getClassAttributes().stream().filter(InnerClassesAttribute.class::isInstance).flatMap(attribute -> ((InnerClassesAttribute) attribute).getClasses().stream()).filter(entry -> internalName.equals(type.getConstPool().getClassName(entry.getInnerClassInfoIndex()))).findFirst().orElse(null);
    }

    /** Objects of an inner class are made on an object of the class around it. */
    boolean isInner(String internalName)
    {
        InnerClassEntry nested = findNested(internalName);
        return nested != null && (nested.getInnerClassAccessFlags() & (AccessFlags.ACC_STATIC | AccessFlags.ACC_INTERFACE)) == 0;
    }

    String nameOfType(String descriptor)
    {
        int dimensions = descriptor.lastIndexOf('[') + 1;
        String element = descriptor.substring(dimensions);
        String name = element.startsWith("L") ? nameOf(element.substring(1, element.length() - 1)) : DescriptorParser.formatFieldDescriptor(element);
        return name + "[]".repeat(dimensions);
    }

    /** Names the class, or the nearest class above it that the source can name. */
    String nameOfThrown(String internalName)
    {
        for (String name = internalName; name != null; name = superClassOf(name))
        {
            try
            {
                return nameOf(name);
            }
            catch (IllegalArgumentException e)
            {
                continue;
            }
        }
        return "Throwable";
    }

    private String superClassOf(String internalName)
    {
        ClassFile type = pool.get(internalName);
        return type == null ? null : type.getSuperClassName();
    }

    /** Throws an IllegalArgumentException that says why when the source cannot call the method. */
    void requireCallable(String owner, String name, String descriptor)
    {
        boolean constructor = name.equals("<init>");
        if (!constructor && !SourceVersion.isName(name))
        {
            throw new IllegalArgumentException(name + " is not a name in Java source");
        }
        for (ClassFile type = pool.get(owner); type != null; type = constructor || type.getSuperClassName() == null ? null : pool.get(type.getSuperClassName()))
        {
            for (MethodEntry method : type.getMethods())
            {
                if (method.getName().equals(name) && method.getDesc().equals(descriptor))
                {
                    requireVisible(type.getClassName(), method.getAccess(), constructor ? "the constructor of " + simple(owner) : name);
                    return;
                }
            }
        }
    }

    private void requireVisible(String declaringClass, int access, String what)
    {
        if ((access & AccessFlags.ACC_PRIVATE) != 0)
        {
            throw new IllegalArgumentException(simple(what) + " is private");
        }
        if ((access & AccessFlags.ACC_SYNTHETIC) != 0)
        {
            throw new IllegalArgumentException(simple(what) + " was made by the compiler and does not exist in source");
        }
        if ((access & AccessFlags.ACC_PUBLIC) == 0 && !packageOf(declaringClass).equals(sourcePackage))
        {
            throw new IllegalArgumentException(simple(what) + " is not public and belongs to another package");
        }
    }

    private static String simple(String name)
    {
        return name.contains(" ") ? name : DescriptorParser.extractSimpleName(name);
    }
}
