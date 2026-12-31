package com.tonic.ui.dialog.filechooser;

import com.tonic.ui.dialog.filechooser.FileChoice.Outcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("What a name typed in the file chooser comes to")
class FileChoiceTest
{

    @TempDir
    Path directory;

    @BeforeEach
    void createFiles() throws IOException
    {
        Files.createDirectory(directory.resolve("libs"));
        for (String name : List.of("app.jar", "b.jar", "odd;name.jar"))
        {
            Files.createFile(directory.resolve(name));
        }
    }

    @Test
    void opensWhatExists()
    {
        FileChooserRequest one = new FileChooserRequest(FileChooserMode.OPEN_FILE, "");
        FileChooserRequest several = new FileChooserRequest(FileChooserMode.OPEN_FILE, "").several();
        expect(one, "app.jar", Outcome.CHOSEN, "app.jar");
        expect(one, '"' + directory.resolve("app.jar").toString() + '"', Outcome.CHOSEN, "app.jar");
        expect(one, "libs", Outcome.GO_TO, "libs");
        expect(one, "missing.jar", Outcome.PROBLEM);
        expect(several, "\"app.jar\"; \"b.jar\"", Outcome.CHOSEN, "app.jar", "b.jar");
        expect(several, "odd;name.jar", Outcome.CHOSEN, "odd;name.jar");
        expect(several, "app.jar; missing.jar", Outcome.PROBLEM);
    }

    @Test
    void selectsOnlyDirectories()
    {
        FileChooserRequest request = new FileChooserRequest(FileChooserMode.SELECT_DIRECTORY, "");
        expect(request, "libs", Outcome.CHOSEN, "libs");
        expect(request, "app.jar", Outcome.PROBLEM);
    }

    @Test
    void savesWithoutLosingAFile()
    {
        FileChooserRequest request = new FileChooserRequest(FileChooserMode.SAVE_FILE, "").ofKind("Jars", "jar");
        expect(request, "new", Outcome.CHOSEN, "new.jar");
        expect(request, "new.JAR", Outcome.CHOSEN, "new.JAR");
        expect(request, "app", Outcome.REPLACE, "app.jar");
        expect(request, "libs", Outcome.GO_TO, "libs");
        expect(request, "missing/new.jar", Outcome.PROBLEM);
    }

    private void expect(FileChooserRequest request, String text, Outcome outcome, String... names)
    {
        FileChoice choice = FileChoice.of(request, directory.toFile(), text);
        assertEquals(outcome, choice.getOutcome(), text);
        assertEquals(List.of(names), choice.getFiles().stream().map(File::getName).collect(Collectors.toList()), text);
    }
}
