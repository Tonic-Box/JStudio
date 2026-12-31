package com.tonic.ui.editor.graph;

import com.tonic.model.MethodEntryModel;
import lombok.Getter;

/** What a graph is drawn of: one method, or all methods of the class. Choices with the same text are equal, so that a choice outlives a change of the class. */
final class MethodChoice
{

    /** The method, or null for all methods. */
    @Getter
    private final MethodEntryModel method;
    private final String text;

    MethodChoice(MethodEntryModel method)
    {
        this.method = method;
        this.text = method == null ? "All Methods" : method.getName() + method.getMethodEntry().getDesc();
    }

    @Override
    public boolean equals(Object other)
    {
        return other instanceof MethodChoice && text.equals(((MethodChoice) other).text);
    }

    @Override
    public int hashCode()
    {
        return text.hashCode();
    }

    @Override
    public String toString()
    {
        return text;
    }
}
