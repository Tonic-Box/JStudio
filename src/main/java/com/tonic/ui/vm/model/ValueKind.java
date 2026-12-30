package com.tonic.ui.vm.model;

/** The kinds of value a debugger slot can hold. */
public enum ValueKind
{
    INT,
    LONG,
    FLOAT,
    DOUBLE,
    REFERENCE,
    NULL;

    /**
     * Classifies a value by its declared type; every type narrower than int is an INT.
     *
     * @param descriptor the type descriptor
     * @param value the value, which tells a null reference from an object
     * @return the kind
     */
    public static ValueKind of(String descriptor, Object value)
    {
        switch (descriptor.charAt(0))
        {
            case 'J':
                return LONG;
            case 'F':
                return FLOAT;
            case 'D':
                return DOUBLE;
            case 'L':
            case '[':
                return value == null ? NULL : REFERENCE;
            default:
                return INT;
        }
    }

    /**
     * Tells whether a value of this kind takes two slots.
     *
     * @return true for long and double
     */
    public boolean isWide()
    {
        return this == LONG || this == DOUBLE;
    }

    /**
     * Tells whether this is a reference, null included.
     *
     * @return true for an object or null
     */
    public boolean isReference()
    {
        return this == REFERENCE || this == NULL;
    }
}
