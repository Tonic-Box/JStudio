package com.tonic.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;

/** What a name in the code stands for: a class, or a method or field of one. */
@Getter
@EqualsAndHashCode
public final class Symbol
{

    /** The internal name of the class, or of the class that declares the member. */
    private final String className;

    /** The method or field, or null for a class. */
    private final MemberName member;

    private Symbol(String className, MemberName member)
    {
        this.className = className;
        this.member = member;
    }

    /**
     * Names a class.
     *
     * @param className its internal name
     * @return the class
     */
    public static Symbol of(String className)
    {
        return new Symbol(className, null);
    }

    /**
     * Names a method or field.
     *
     * @param member its full name
     * @return the method or field
     */
    public static Symbol of(MemberName member)
    {
        return new Symbol(member.getOwner(), member);
    }

    /**
     * Tells a method from classes and fields.
     *
     * @return true for a method
     */
    public boolean isMethod()
    {
        return member != null && member.isMethod();
    }

    @Override
    public String toString()
    {
        return member == null ? className : member.toString();
    }
}
