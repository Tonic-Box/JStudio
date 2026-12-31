package com.tonic.script.store;

import java.util.Comparator;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.script.run.ScriptLanguage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("the script store")
class ScriptStoreTest
{

    @TempDir
    Path folder;

    private List<String> names() throws IOException
    {
        return ScriptStore.loadAll(folder).stream().map(Script::getName).sorted().collect(Collectors.toList());
    }

    @Test
    @DisplayName("gives a script back as it was saved, however long it is")
    void roundTrip() throws IOException
    {
        String source = "def text = \"a \\\\ \\\" { } \\u00e9 \u00e9\"\n// next\n".repeat(20_000);
        ScriptStore.saveIn(folder, new Script("Long One", ScriptLanguage.GROOVY, source));

        Script loaded = ScriptStore.loadAll(folder).get(0);

        assertEquals("Long One", loaded.getName());
        assertEquals(ScriptLanguage.GROOVY, loaded.getLanguage());
        assertEquals(source, loaded.getContent());
    }

    @Test
    @DisplayName("keeps scripts whose names differ only in punctuation apart")
    void punctuationDoesNotCollide() throws IOException
    {
        ScriptStore.saveIn(folder, new Script("my script", ScriptLanguage.JSTUDIO, "log('a');"));
        ScriptStore.saveIn(folder, new Script("my.script", ScriptLanguage.JSTUDIO, "log('b');"));

        assertEquals(List.of("my script", "my.script"), names());
    }

    @Test
    @DisplayName("reads scripts of earlier versions and plain files by their endings")
    void otherFiles() throws IOException
    {
        Files.writeString(folder.resolve("old.yabr-script"), "{\n  \"name\": \"Old\",\n  \"mode\": \"ast\",\n  \"script\": \"log('a');\"\n}");
        Files.writeString(folder.resolve("plain.groovy"), "// @name: Plain\nprintln 1");

        assertEquals(List.of("Old", "Plain"), names());
        assertEquals(List.of(ScriptLanguage.GROOVY, ScriptLanguage.JSTUDIO), ScriptStore.loadAll(folder).stream().map(Script::getLanguage).sorted(Comparator.comparing(Enum::name)).collect(Collectors.toList()));
    }
}
