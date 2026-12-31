package com.tonic.script.run;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.script.ScriptFixture;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

@DisplayName("running a script")
class ScriptRunTest
{

    private static final String REMOVE_PRINTS = "ast.onMethodCall((call) => { if (call.owner == 'java/io/PrintStream') return ast.remove(); });";

    @TempDir
    Path folder;

    private ScriptFixture fixture;

    @BeforeEach
    void open() throws IOException
    {
        fixture = new ScriptFixture(folder, "Shop", "public class Shop { final int tax; Shop() { this(3); } Shop(int tax) { this.tax = tax; System.out.println(name()); } String name() { return \"shop\"; } int sell(int price) { int sum = 0; for (int i = 0; i < price; i++) { sum += i > 2 ? i : -i; } Runnable late = () -> System.out.println(price); late.run(); System.out.println(sum); return sum + tax; } }");
    }

    private byte[] classBytes() throws IOException
    {
        return fixture.getProject().getClass("com/example/Shop").getClassFile().write();
    }

    private List<String> callsLeft()
    {
        fixture.run(ScriptLanguage.JSTUDIO, "ast.onMethodCall((call, target) => log(target.methodName + ' ' + call.name));");
        return fixture.getOutput();
    }

    @ParameterizedTest(name = "in {0}")
    @DisplayName("changes constructors, loops and lambdas and leaves every other call")
    @CsvSource(delimiter = '#', value = {"JSTUDIO#" + REMOVE_PRINTS, "GROOVY#ast.onMethodCall { call -> call.owner == 'java/io/PrintStream' ? ast.remove() : ast.keep() }"}, quoteCharacter = '\0')
    void changesCode(ScriptLanguage language, String source)
    {
        ScriptOutcome outcome = fixture.run(language, source);

        assertEquals("Done, 3 changes in 1 class", outcome.toString(), fixture.getOutput().toString());
        assertEquals(List.of("<init> this", "<init> super", "sell run"), callsLeft());
    }

    @ParameterizedTest(name = "in {0}")
    @DisplayName("runs the script itself once, however many methods its handlers are called for")
    @EnumSource(ScriptLanguage.class)
    void runsOnce(ScriptLanguage language)
    {
        fixture.run(language, "log('once'); " + (language == ScriptLanguage.GROOVY ? "ast.onReturn { node -> null }; ast.onEnd { log('end') }" : "ast.onReturn((node) => null); ast.onEnd(() => log('end'));"));

        assertEquals(List.of("once", "end"), fixture.getOutput());
    }

    @Test
    @DisplayName("changes nothing when a handler fails after others made changes")
    void failureChangesNothing() throws IOException
    {
        byte[] before = classBytes();

        ScriptOutcome outcome = fixture.run(ScriptLanguage.JSTUDIO, REMOVE_PRINTS + "\nast.onEnd(() => missing());");

        assertEquals(ScriptOutcome.Ending.FAILED, outcome.getEnding());
        assertEquals("Line 2: 'missing' is not defined", outcome.getFailure());
        assertArrayEquals(before, classBytes());
    }

    @ParameterizedTest(name = "in {0}")
    @DisplayName("ends when it is stopped")
    @EnumSource(ScriptLanguage.class)
    void stops(ScriptLanguage language)
    {
        CompletableFuture<ScriptOutcome> run = CompletableFuture.supplyAsync(() -> fixture.run(language, "log('started'); while (true) { }"));

        ScriptOutcome outcome = assertTimeoutPreemptively(Duration.ofSeconds(30), () ->
        {
            while (fixture.getOutput().isEmpty())
            {
                Thread.sleep(10);
            }
            fixture.stop();
            return run.get();
        });

        assertEquals(ScriptOutcome.Ending.STOPPED, outcome.getEnding());
    }

    @Test
    @DisplayName("writes no file outside the export folder when it is confined")
    void confinedToFolder()
    {
        Path outside = folder.resolve("outside.json").toAbsolutePath();

        ScriptOutcome outcome = fixture.run(ScriptLanguage.JSTUDIO, "results.add(1); results.exportJson('" + outside.toString().replace('\\', '/') + "');");

        assertEquals(ScriptOutcome.Ending.FAILED, outcome.getEnding());
        assertTrue(Files.notExists(outside));
    }
}
