package com.tonic.script.reference;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Everything scripts can use. The Script Editor shows it and plugins can read it. */
public final class ScriptReference
{

    private static final List<ScriptReferencePage> PAGES = Stream.of("overview", "language", "groovy", "ast", "factory", "ir", "annotations", "project", "callgraph", "dataflow", "dependencies", "patterns", "strings", "types", "simulation", "results", "pipeline", "live", "examples").map(ScriptReference::read).collect(Collectors.toUnmodifiableList());

    private ScriptReference()
    {
    }

    /** @return the pages in the order they are best read in */
    public static List<ScriptReferencePage> getPages()
    {
        return PAGES;
    }

    /** @return the text of all pages, in Markdown */
    public static String getText()
    {
        return PAGES.stream().map(ScriptReferencePage::getText).collect(Collectors.joining("\n"));
    }

    private static ScriptReferencePage read(String name)
    {
        try (InputStream in = Objects.requireNonNull(ScriptReference.class.getResourceAsStream(name + ".md"), name))
        {
            return new ScriptReferencePage(name, new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n"));
        }
        catch (IOException e)
        {
            throw new IllegalStateException("The reference page " + name + " could not be read", e);
        }
    }
}
