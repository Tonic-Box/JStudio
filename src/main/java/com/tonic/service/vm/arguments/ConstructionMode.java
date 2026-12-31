package com.tonic.service.vm.arguments;

import lombok.AllArgsConstructor;

/** How an object that is passed to a method is made. */
@AllArgsConstructor
public enum ConstructionMode
{
    CONSTRUCTOR("Call a constructor"),
    FACTORY_METHOD("Call a static method that returns it"),
    FIELD_INJECTION("Set its fields, without a constructor"),
    TEMPLATE("Use a saved template"),
    NULL("Null");

    private final String displayName;

    @Override
    public String toString()
    {
        return displayName;
    }
}
