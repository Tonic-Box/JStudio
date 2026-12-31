package com.tonic.service.debug;

import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import lombok.Getter;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** A value of a stopped program with its name: a local variable, a field, an element or a value on the operand stack. */
public final class Variable
{
    @Getter
    private final String name;
    /** The type the variable is declared with, as a descriptor. */
    private final String descriptor;
    /** The readable name of the type the value has. */
    @Getter
    private final String type;
    @Getter
    private final String value;
    /** Where a local variable is kept, or null for other values. */
    private final LocalSlot slot;
    private final Supplier<List<Variable>> parts;
    private final Consumer<Object> writer;

    /**
     * Describes a variable.
     *
     * @param name its name
     * @param descriptor the type it is declared with, or null when that is not known
     * @param type the readable name of the type of its value
     * @param value its value as text
     * @param slot where it is kept if it is a local variable, or null
     * @param parts reads its fields or elements, or null when it has none
     * @param writer takes a new value, or null when it cannot be changed
     */
    public Variable(String name, String descriptor, String type, String value, LocalSlot slot, Supplier<List<Variable>> parts, Consumer<Object> writer)
    {
        this.name = name;
        this.descriptor = descriptor;
        this.type = type;
        this.value = value;
        this.slot = slot;
        this.parts = parts;
        this.writer = writer;
    }

    /**
     * Gives the slot of a local variable.
     *
     * @return the slot, or -1 for other values
     */
    public int getSlot()
    {
        return slot == null ? -1 : slot.getSlot();
    }

    /**
     * Tells where a local variable first gets a value.
     *
     * @return the bytecode offset of the instruction, or -1 for parameters and other values
     */
    public int getAssignedAt()
    {
        return slot == null ? -1 : slot.getAssignedAt();
    }

    /**
     * Tells objects and arrays from plain values.
     *
     * @return true if the value has fields or elements to look into
     */
    public boolean hasParts()
    {
        return parts != null;
    }

    /**
     * Reads the fields or elements of the value.
     *
     * @return the parts, which are empty for a plain value
     */
    public List<Variable> getParts()
    {
        return parts == null ? List.of() : parts.get();
    }

    /**
     * Tells whether the variable can be given another value.
     *
     * @return true if it can
     */
    public boolean isEditable()
    {
        return writer != null && descriptor != null;
    }

    /**
     * Gives the variable another value.
     *
     * @param text the value the way Java writes it, such as 5, 0x1F, 'a', true, "text" or null
     * @throws IllegalArgumentException if the text is not a value of the type of the variable
     */
    public void assign(String text)
    {
        if (!isEditable())
        {
            throw new IllegalArgumentException(name + " cannot be changed");
        }
        try
        {
            writer.accept(ValueParser.parse(text, descriptor));
        }
        catch (ValueParseException e)
        {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }
}
