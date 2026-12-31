package com.tonic.service.vm.arguments;

import lombok.AllArgsConstructor;

/** Where a value that is passed to a method comes from. */
@AllArgsConstructor
public enum ValueMode
{
    FIXED("Value"),
    FUZZ("Fuzz"),
    OBJECT_SPEC("Object"),
    NULL("Null");

    private final String displayName;

    @Override
    public String toString()
    {
        return displayName;
    }
}
