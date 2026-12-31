package com.tonic.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tonic.yabr.builder.ClassBuilder;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("a headless command tells by its exit code and output how it went")
class HeadlessRunnerTest
{

    @TempDir
    Path folder;

    private Path target;

    @BeforeEach
    void writeTarget() throws Exception
    {
        target = folder.resolve("Target.class");
        Files.write(target, ClassBuilder.create("a/Target").build().write());
    }

    @Test
    @DisplayName("0 is success, 1 a plugin that failed, 2 input the command cannot work with")
    void exitCodes() throws Exception
    {
        Path corrupt = Files.writeString(folder.resolve("corrupt.jar"), "no jar");
        String good = script("good.groovy", "results.add(com.tonic.plugin.result.Finding.info('found', null))");

        assertEquals(0, run("run", target.toString(), "-p", good).code);
        assertEquals(1, run("run", target.toString(), "-p", script("bad.groovy", "assert 1 == 2")).code);
        assertEquals(1, run("batch", target.toString(), corrupt.toString(), "-p", good).code);
        assertEquals(2, run("run", corrupt.toString(), "-p", good).code);
        assertEquals(2, run("run", target.toString(), "-p", good, "--dry-run").code);
        assertEquals(2, run("info", target.toString(), "-c", "a.Missing").code);
    }

    @Test
    @DisplayName("standard output holds the result alone, readable in any character set")
    void onlyTheResultIsPrinted() throws Exception
    {
        String script = script("noisy.groovy", "println 'noise'; log.info('noise'); results.add(com.tonic.plugin.result.Finding.info('\u4e2d\\u0007' + config.getString('mark').get(), null))");

        Run run = run("run", target.toString(), "-p", script, "-f", "json", "-P", "mark=x");

        JsonObject result = JsonParser.parseString(run.output).getAsJsonObject();
        assertTrue(result.get("success").getAsBoolean());
        assertEquals("\u4e2d\u0007x", result.getAsJsonArray("findings").get(0).getAsJsonObject().get("message").getAsString());
        assertTrue(run.output.chars().allMatch(c -> c < 0x7F));
    }

    @Test
    @DisplayName("sources and matches are printed alone or written to a file")
    void decompilesAndQueries() throws Exception
    {
        Path classes = Files.createDirectories(folder.resolve("classes/a"));
        Files.write(classes.resolve("Target.class"), Files.readAllBytes(target));
        Files.write(classes.resolve("Other.class"), ClassBuilder.create("a/Other").addMethod(9, "go", "()V").code().invokestatic("java/lang/System", "gc", "()V").vreturn().end().end().build().write());
        String both = folder.resolve("classes").toString();
        String hits = "FIND methods WHERE HAS call WHERE (name == 'gc')";

        assertTrue(run("decompile", target.toString()).output.startsWith("package a;"));
        assertEquals(2, run("decompile", both).code, "which of the classes to print is not said");
        assertTrue(run("decompile", both, "-c", "a.Other").output.contains("System.gc()"));
        assertEquals(0, run("decompile", both, "-o", folder.resolve("out").toString()).code);
        assertTrue(Files.readString(folder.resolve("out/a/Other.java")).contains("System.gc()"));

        assertTrue(run("query", both, hits).output.startsWith("a/Other.go()V\n  @0 "));
        assertEquals("a/Other", JsonParser.parseString(run("query", both, hits, "-f", "json").output).getAsJsonObject().getAsJsonArray("matches").get(0).getAsJsonObject().get("className").getAsString());
        assertEquals(2, run("query", both, "FIND nothing at all").code);
    }

    private String script(String name, String source) throws Exception
    {
        return Files.writeString(folder.resolve(name), source).toString();
    }

    private static Run run(String... args) throws Exception
    {
        PrintStream standardOutput = System.out;
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        System.setOut(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try
        {
            int code = HeadlessRunner.run(args);
            return new Run(code, printed.toString(StandardCharsets.UTF_8));
        }
        finally
        {
            System.setOut(standardOutput);
        }
    }

    private static final class Run
    {
        private final int code;
        private final String output;

        private Run(int code, String output)
        {
            this.code = code;
            this.output = output;
        }
    }
}
