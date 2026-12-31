package com.tonic.model;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.Utf8Item;
import com.tonic.util.AccessFlags;
import com.tonic.util.Hashes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.io.IOException;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The UI-side model of one class: its parsed class file, member models keyed by name plus descriptor, display data, and the cached decompiled source. */
@Getter
public class ClassEntryModel
{

    private ClassFile classFile;
    private volatile Map<String, MethodEntryModel> methods = Map.of();
    private volatile Map<String, FieldEntryModel> fields = Map.of();
    @Getter(AccessLevel.NONE)
    private volatile String contentHash;

    private String simpleName;
    private String packageName;
    private String displayName;
    private String iconKey;

    /** The source written for the class as it is, which may be given up when memory is short. */
    @Getter(AccessLevel.NONE)
    private SoftReference<ClassSource> source = new SoftReference<>(null);

    @Getter(AccessLevel.NONE)
    private int sourceVersion;

    @Setter(AccessLevel.PACKAGE)
    @Getter(AccessLevel.NONE)
    private ProjectModel project;

    /**
     * Wraps a parsed class, building its display data and member models.
     *
     * @param classFile the parsed class
     */
    public ClassEntryModel(ClassFile classFile)
    {
        this.classFile = classFile;
        buildDisplayData();
        buildMemberModels();
    }

    private void buildDisplayData()
    {
        String className = classFile.getClassName();
        int lastSlash = className.lastIndexOf('/');
        if (lastSlash >= 0)
        {
            this.packageName = className.substring(0, lastSlash).replace('/', '.');
            this.simpleName = className.substring(lastSlash + 1);
        }
        else
        {
            this.packageName = "";
            this.simpleName = className;
        }
        this.displayName = simpleName;

        int access = classFile.getAccess();
        if (AccessFlags.isAnnotation(access))
        {
            this.iconKey = "annotation";
        }
        else if (AccessFlags.isInterface(access))
        {
            this.iconKey = "interface";
        }
        else if (AccessFlags.isEnum(access))
        {
            this.iconKey = "enum";
        }
        else
        {
            this.iconKey = "class";
        }
    }

    /** Rebuilds the members and display data after the class file was changed in place, drops everything cached from its bytecode, and tells the project. */
    public void bytecodeChanged()
    {
        rebuild();
        if (project != null)
        {
            project.classChanged(this);
        }
    }

    void rebuild()
    {
        contentHash = null;
        buildDisplayData();
        buildMemberModels();
        invalidateSource();
    }

    private void buildMemberModels()
    {
        Map<String, MethodEntryModel> methodModels = new LinkedHashMap<>();
        for (MethodEntry method : classFile.getMethods())
        {
            methodModels.put(method.getName() + method.getDesc(), new MethodEntryModel(method, this));
        }

        Map<String, FieldEntryModel> fieldModels = new LinkedHashMap<>();
        for (FieldEntry field : classFile.getFields())
        {
            fieldModels.put(field.getName() + field.getDesc(), new FieldEntryModel(field, this));
        }

        this.methods = methodModels;
        this.fields = fieldModels;
    }

    /**
     * Hashes the class's bytes, remembering the hash until the class is reported changed.
     *
     * @return the SHA-256 of the class as it would be written
     * @throws IOException if the class cannot be written
     */
    public String contentHash() throws IOException
    {
        String known = contentHash;
        if (known == null)
        {
            known = Hashes.of(classFile.write());
            contentHash = known;
        }
        return known;
    }

    /** Forgets the remembered hash, so that the next one is taken from the bytecode as it is. */
    public void forgetContentHash()
    {
        contentHash = null;
    }

    /**
     * The class's name.
     *
     * @return the internal name, with slashes
     */
    public String getClassName()
    {
        return classFile.getClassName();
    }

    /**
     * The superclass's name.
     *
     * @return the superclass's internal name, as the class file records it
     */
    public String getSuperClassName()
    {
        return classFile.getSuperClassName();
    }

    /**
     * Resolves the names of the directly implemented interfaces from the constant pool.
     *
     * @return a new list of internal names, skipping entries that do not resolve
     */
    public List<String> getInterfaceNames()
    {
        List<String> names = new ArrayList<>();
        for (Integer ifaceIndex : classFile.getInterfaces())
        {
            ClassRefItem classRef = (ClassRefItem) classFile.getConstPool().getItem(ifaceIndex);
            if (classRef != null)
            {
                Utf8Item nameItem = (Utf8Item) classFile.getConstPool().getItem(classRef.getValue());
                if (nameItem != null)
                {
                    names.add(nameItem.getValue());
                }
            }
        }
        return names;
    }

    /**
     * The class's access flags.
     *
     * @return the raw access flags from the class file
     */
    public int getAccessFlags()
    {
        return classFile.getAccess();
    }

    /**
     * Reports whether the class is an interface.
     *
     * @return true if the interface flag is set
     */
    public boolean isInterface()
    {
        return AccessFlags.isInterface(classFile.getAccess());
    }

    /**
     * Reports whether the class is an enum.
     *
     * @return true if the enum flag is set
     */
    public boolean isEnum()
    {
        return AccessFlags.isEnum(classFile.getAccess());
    }

    /**
     * Reports whether the class is an annotation type.
     *
     * @return true if the annotation flag is set
     */
    public boolean isAnnotation()
    {
        return AccessFlags.isAnnotation(classFile.getAccess());
    }

    /**
     * Reports whether the class is abstract.
     *
     * @return true if the abstract flag is set
     */
    public boolean isAbstract()
    {
        return AccessFlags.isAbstract(classFile.getAccess());
    }

    /**
     * Reports whether the class is public.
     *
     * @return true if the public flag is set
     */
    public boolean isPublic()
    {
        return AccessFlags.isPublic(classFile.getAccess());
    }

    /**
     * Reports whether the class is final.
     *
     * @return true if the final flag is set
     */
    public boolean isFinal()
    {
        return AccessFlags.isFinal(classFile.getAccess());
    }

    /**
     * Looks up a method.
     *
     * @param name the method name
     * @param descriptor the method descriptor
     * @return the method, or null if the class declares none with that name and descriptor
     */
    public MethodEntryModel getMethod(String name, String descriptor)
    {
        return methods.get(name + descriptor);
    }

    /**
     * Lists the declared methods, constructors and static initializer included.
     *
     * @return a new list of the methods, in no fixed order
     */
    public List<MethodEntryModel> getMethods()
    {
        return new ArrayList<>(methods.values());
    }

    /**
     * Finds the class's public static main entry point taking a string array.
     *
     * @return the main method, or null if the class has none
     */
    public MethodEntryModel getMainMethod()
    {
        MethodEntryModel main = methods.get("main([Ljava/lang/String;)V");
        return main != null && main.isPublic() && main.isStatic() ? main : null;
    }

    /**
     * Reports whether the class has a runnable public static main entry point.
     *
     * @return true if the main method exists
     */
    public boolean hasMainMethod()
    {
        return getMainMethod() != null;
    }

    /**
     * Looks up a field.
     *
     * @param name the field name
     * @param descriptor the field descriptor
     * @return the field, or null if the class declares none with that name and descriptor
     */
    public FieldEntryModel getField(String name, String descriptor)
    {
        return fields.get(name + descriptor);
    }

    /**
     * Lists the declared fields.
     *
     * @return a new list of the fields, in no fixed order
     */
    public List<FieldEntryModel> getFields()
    {
        return new ArrayList<>(fields.values());
    }

    /**
     * Returns the source that was written for the class as it is.
     *
     * @return the source, or null when it has to be written first
     */
    public synchronized ClassSource getSource()
    {
        return source.get();
    }

    /**
     * Returns the version of what the class's source is written from, which changes with the class and with the classes its source shows or names.
     *
     * @return the version
     */
    public synchronized int getSourceVersion()
    {
        return sourceVersion;
    }

    /**
     * Keeps the source written for the class, unless what it was written from has changed since.
     *
     * @param written the source
     * @param version the version it was written from
     * @return true if it is the source of the class as it is
     */
    public synchronized boolean keepSource(ClassSource written, int version)
    {
        if (version != sourceVersion)
        {
            return false;
        }
        source = new SoftReference<>(written);
        return true;
    }

    /** Gives up the source of the class and of the classes whose source shows this one. */
    public void invalidateSource()
    {
        synchronized (this)
        {
            source = new SoftReference<>(null);
            sourceVersion++;
        }
        if (project != null)
        {
            project.invalidateEnclosingSource(this);
        }
    }

    /**
     * Names the class whose source shows this one.
     *
     * @return the internal name of the class this one is declared in, as a member or in its code, or null for a top-level class
     */
    public String getEnclosingClassName()
    {
        return classFile.getEnclosingMethod() != null ? classFile.getEnclosingMethod().getEnclosingClassName() : classFile.getDeclaringClassName();
    }

    /**
     * Swaps in new bytecode for the class, in the project's class pool too.
     *
     * @param newClassFile the replacement class file
     */
    public void updateClassFile(ClassFile newClassFile)
    {
        this.classFile = newClassFile;
        bytecodeChanged();
    }

    @Override
    public String toString()
    {
        return displayName;
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj) return true;
        if (obj == null || getClass() != obj.getClass()) return false;
        ClassEntryModel other = (ClassEntryModel) obj;
        return getClassName().equals(other.getClassName());
    }

    @Override
    public int hashCode()
    {
        return getClassName().hashCode();
    }
}
