package com.tonic.service.vm.arguments;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** A named way to make an object, for use in several places. */
@Getter
@AllArgsConstructor
public final class ObjectTemplate
{

    private final String name;
    private final ObjectSpec spec;
}
