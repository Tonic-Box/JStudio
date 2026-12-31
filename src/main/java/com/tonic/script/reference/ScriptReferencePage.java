package com.tonic.script.reference;

import lombok.Getter;

/** A page of the script reference, in Markdown. */
@Getter
public final class ScriptReferencePage
{

    private final String name;
    private final String title;
    private final String text;

    /**
     * Creates the page.
     *
     * @param name its short name, that of the helper it describes if it describes one
     * @param text its text, whose first line is the title
     */
    ScriptReferencePage(String name, String text)
    {
        this.name = name;
        this.title = text.substring(0, text.indexOf('\n')).replaceFirst("^# ", "");
        this.text = text;
    }

    @Override
    public String toString()
    {
        return title;
    }
}
