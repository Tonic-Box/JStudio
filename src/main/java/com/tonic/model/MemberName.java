package com.tonic.model;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The name of a method or field: the internal name of the class that declares it, its own name and its descriptor. */
@Getter
@EqualsAndHashCode
@RequiredArgsConstructor
public final class MemberName
{

    private final String owner;
    private final String name;
    private final String descriptor;

    /**
     * Tells a method from a field.
     *
     * @return true for a method
     */
    public boolean isMethod()
    {
        return descriptor.startsWith("(");
    }

    @Override
    public String toString()
    {
        return owner + "." + name + (isMethod() ? "" : " ") + descriptor;
    }
}
