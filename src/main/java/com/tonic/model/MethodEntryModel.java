package com.tonic.model;

import com.tonic.yabr.parser.MethodEntry;
import com.tonic.util.AccessFlags;
import com.tonic.util.DescriptorParser;
import lombok.Getter;

/** The UI-side model of one method: its parsed entry, owning class and display signature. */
@Getter
public class MethodEntryModel
{

    private final MethodEntry methodEntry;
    private final ClassEntryModel owner;

    /**
     * Wraps a parsed method.
     *
     * @param methodEntry the parsed method
     * @param owner the model of the declaring class
     */
    public MethodEntryModel(MethodEntry methodEntry, ClassEntryModel owner)
    {
        this.methodEntry = methodEntry;
        this.owner = owner;
    }

    /** @return the current name followed by the readable parameter types in parentheses */
    public String getDisplaySignature()
    {
        return methodEntry.getName() + "(" + DescriptorParser.formatMethodParams(methodEntry.getDesc()) + ")";
    }

    /** @return the name of the icon for the method's visibility */
    public String getIconKey()
    {
        int access = methodEntry.getAccess();
        if (AccessFlags.isPublic(access))
        {
            return "method_public";
        }
        if (AccessFlags.isPrivate(access))
        {
            return "method_private";
        }
        return AccessFlags.isProtected(access) ? "method_protected" : "method_package";
    }

    /**
     * The method's name.
     *
     * @return the method name
     */
    public String getName()
    {
        return methodEntry.getName();
    }

    /**
     * The method's descriptor.
     *
     * @return the descriptor
     */
    public String getDescriptor()
    {
        return methodEntry.getDesc();
    }

    /**
     * The method's access flags.
     *
     * @return the raw access flags
     */
    public int getAccessFlags()
    {
        return methodEntry.getAccess();
    }

    /**
     * Reports whether the method is static.
     *
     * @return true if the static flag is set
     */
    public boolean isStatic()
    {
        return AccessFlags.isStatic(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is abstract.
     *
     * @return true if the abstract flag is set
     */
    public boolean isAbstract()
    {
        return AccessFlags.isAbstract(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is native.
     *
     * @return true if the native flag is set
     */
    public boolean isNative()
    {
        return AccessFlags.isNative(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is synchronized.
     *
     * @return true if the synchronized flag is set
     */
    public boolean isSynchronized()
    {
        return AccessFlags.isSynchronized(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is final.
     *
     * @return true if the final flag is set
     */
    public boolean isFinal()
    {
        return AccessFlags.isFinal(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is public.
     *
     * @return true if the public flag is set
     */
    public boolean isPublic()
    {
        return AccessFlags.isPublic(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is private.
     *
     * @return true if the private flag is set
     */
    public boolean isPrivate()
    {
        return AccessFlags.isPrivate(methodEntry.getAccess());
    }

    /**
     * Reports whether the method is protected.
     *
     * @return true if the protected flag is set
     */
    public boolean isProtected()
    {
        return AccessFlags.isProtected(methodEntry.getAccess());
    }

    /**
     * Reports whether the method has a body.
     *
     * @return true if it has a code attribute
     */
    public boolean hasCode()
    {
        return methodEntry.getCodeAttribute() != null;
    }

    /**
     * Reports whether the method is a constructor.
     *
     * @return true if it is named init
     */
    public boolean isConstructor()
    {
        return "<init>".equals(methodEntry.getName());
    }

    /**
     * Reports whether the method is the static initializer.
     *
     * @return true if it is named clinit
     */
    public boolean isStaticInitializer()
    {
        return "<clinit>".equals(methodEntry.getName());
    }

    @Override
    public String toString()
    {
        return getDisplaySignature();
    }
}
