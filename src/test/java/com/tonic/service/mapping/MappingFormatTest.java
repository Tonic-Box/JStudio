package com.tonic.service.mapping;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("mapping files say what their format means by them")
class MappingFormatTest
{

    @TempDir
    Path folder;

    private MappingFile read(String... lines) throws IOException
    {
        return MappingFormat.read(Files.write(folder.resolve("mappings"), List.of(lines)).toFile());
    }

    @ParameterizedTest
    @EnumSource(MappingFormat.class)
    void readsWhatItWrote(MappingFormat format) throws IOException
    {
        Renames renames = new Renames(Map.of("a", "game/Player", "a$b", "game/Player$State"), Map.of(new MemberName("a", "c", "(I[[La$b;J)[La;"), "move", new MemberName("a", "c", "[I"), "path", new MemberName("Kept", "d", "()V"), "tick"));
        File file = folder.resolve("written").toFile();

        format.write(renames, file);
        MappingFile read = MappingFormat.read(file);
        List<String> namespaces = read.getNamespaces();
        boolean isReadableFirst = format == MappingFormat.PROGUARD;
        Renames back = read.between(namespaces.get(isReadableFirst ? 1 : 0), namespaces.get(isReadableFirst ? 0 : 1));

        assertEquals(renames.getClasses(), back.getClasses());
        assertEquals(renames.getMembers(), back.getMembers());
    }

    @Test
    void takesInlinedMethodsForWhatTheyAre() throws IOException
    {
        MappingFile file = read("# compiler: R8", "app.Main -> a:", "# {\"id\":\"sourceFile\",\"fileName\":\"Main.java\"}", "    1:3:void app.Util.log(java.lang.String):10:12 -> b", "    1:3:void start(int):20 -> b", "    4:4:void start(int):25:25 -> b", "    5:5:void stop():30:30 -> b", "    app.Main next -> b");

        assertEquals(Map.of(new MemberName("a", "b", "(I)V"), "start", new MemberName("a", "b", "()V"), "stop", new MemberName("a", "b", "La;"), "next"), file.between("obfuscated", "original").getMembers());
    }

    @Test
    void goesBetweenAnyTwoNamespaces() throws IOException
    {
        MappingFile file = read("tiny\t2\t0\tofficial\tmiddle\tnamed", "c\ta\tclass_1\tgame/Player", "\tc\ta comment", "\tm\t(La;)V\tb\tmethod_1\tmove", "\t\tp\t1\t\t\tother", "\tf\tI\tc\tfield_1\t", "c\td\tclass_2\t");

        Renames renames = file.between("middle", "named");
        assertEquals(Map.of("class_1", "game/Player", "class_2", "d"), renames.getClasses());
        assertEquals(Map.of(new MemberName("class_1", "method_1", "(Lclass_1;)V"), "move", new MemberName("class_1", "field_1", "I"), "c"), renames.getMembers());
        assertEquals(1, file.countClasses("middle", "class_2"::equals));
    }

    @Test
    void refusesWhatItCannotReadOrWrite()
    {
        assertThrows(IOException.class, () -> read("{\"name\": \"no mappings\"}"));
        assertThrows(IOException.class, () -> read("CL: a b", "MD: a/b ()V c/d"));
        Renames spaced = new Renames(Map.of("a b", "c"), Map.of());
        assertThrows(IOException.class, () -> MappingFormat.SRG.write(spaced, folder.resolve("srg").toFile()));
    }
}
