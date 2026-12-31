package com.tonic.ui.script;

import com.tonic.script.run.ScriptLanguage;
import com.tonic.script.store.Script;
import com.tonic.script.store.ScriptStore;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** The scripts that come with JStudio. */
final class ScriptExamples
{

    private static final List<String> FILES = List.of("remove-debug-prints.js", "count-method-calls.js", "fold-constants.js", "strip-named-annotations.js", "largest-methods.groovy");

    private ScriptExamples()
    {
    }

    /**
     * Reads the examples.
     *
     * @return new scripts, in the order they are shown in
     */
    static List<Script> load()
    {
        return FILES.stream().map(ScriptExamples::read).collect(Collectors.toList());
    }

    /**
     * Gives a script to start from.
     *
     * @param language its language
     * @return a new script
     */
    static Script template(ScriptLanguage language)
    {
        return read(language == ScriptLanguage.GROOVY ? "new.groovy" : "new.js");
    }

    private static Script read(String file)
    {
        try (InputStream in = Objects.requireNonNull(ScriptExamples.class.getResourceAsStream("examples/" + file), file))
        {
            return ScriptStore.parse(file, new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        catch (IOException e)
        {
            throw new IllegalStateException("The example " + file + " could not be read", e);
        }
    }
}
