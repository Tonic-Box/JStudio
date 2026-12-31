package com.tonic.script.store;

import com.tonic.script.run.ScriptLanguage;
import java.nio.file.Path;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

/** A script with its name and language, as kept in a file. */
@Getter
@Setter
public final class Script
{

    private String name;
    private String description = "";
    private ScriptLanguage language;
    private String content;
    private Path file;

    @Setter(AccessLevel.NONE)
    private String savedContent;

    @Setter(AccessLevel.NONE)
    private ScriptLanguage savedLanguage;

    /**
     * Creates a script that is not in a file yet.
     *
     * @param name its name
     * @param language the language it is written in
     * @param content its source
     */
    public Script(String name, ScriptLanguage language, String content)
    {
        this.name = name;
        this.language = language;
        this.content = content.replace("\r\n", "\n");
        markSaved();
    }

    /** Takes the script as it is now for the state nothing is lost of when it is given up. */
    void markSaved()
    {
        savedContent = content;
        savedLanguage = language;
    }

    /**
     * Says whether the source or the language was changed since the script was created, loaded or saved.
     *
     * @return whether it was
     */
    public boolean isModified()
    {
        return !content.equals(savedContent) || language != savedLanguage;
    }

    /** Takes back what was changed since the script was created, loaded or saved. */
    public void revert()
    {
        content = savedContent;
        language = savedLanguage;
    }

    /**
     * Reads a comment of the form // @key: value from a script's source.
     *
     * @param content the source
     * @param key the key
     * @return the value of the first such comment, or null when there is none
     */
    public static String header(String content, String key)
    {
        return content.lines().map(String::strip).filter(line -> line.matches("//\\s*@" + key + ":.*")).map(line -> line.substring(line.indexOf(':') + 1).strip()).findFirst().orElse(null);
    }

    /**
     * Reads the language a script's source says it is written in.
     *
     * @param content the source
     * @return the language of its // @language: comment, or null when it has none
     */
    public static ScriptLanguage languageOf(String content)
    {
        return ScriptLanguage.named(header(content, "language"));
    }

    @Override
    public String toString()
    {
        return name;
    }
}
