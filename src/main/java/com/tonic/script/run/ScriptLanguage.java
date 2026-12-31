package com.tonic.script.run;

import com.tonic.script.engine.ScriptSyntaxException;
import com.tonic.script.groovy.GroovyProgram;
import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** The languages a script can be written in. */
@Getter
@RequiredArgsConstructor
public enum ScriptLanguage
{

    JSTUDIO("JStudio")
    {
        @Override
        public ScriptProgram compile(String source) throws ScriptSyntaxException
        {
            return new JStudioProgram(source);
        }
    },
    GROOVY("Groovy")
    {
        @Override
        public ScriptProgram compile(String source) throws ScriptSyntaxException
        {
            return new GroovyProgram(source);
        }
    };

    private final String displayName;

    /**
     * Reads a script.
     *
     * @param source its source
     * @return the script, ready to run
     * @throws ScriptSyntaxException if the source has mistakes
     */
    public abstract ScriptProgram compile(String source) throws ScriptSyntaxException;

    /**
     * Finds a language by its name.
     *
     * @param name the name, ignoring case; the transform modes scripts used to have stand for the JStudio language
     * @return the language, or null when there is none of that name
     */
    public static ScriptLanguage named(String name)
    {
        String wanted = name == null ? "" : name.trim();
        if (wanted.matches("(?i)ast|ir|both"))
        {
            return JSTUDIO;
        }
        return Arrays.stream(values()).filter(language -> language.name().equalsIgnoreCase(wanted)).findFirst().orElse(null);
    }

    @Override
    public String toString()
    {
        return displayName;
    }
}
