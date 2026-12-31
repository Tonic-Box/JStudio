package com.tonic.script.engine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("the JStudio script language")
class ScriptLanguageTest
{

    private static String run(String source) throws ScriptSyntaxException
    {
        StringBuilder written = new StringBuilder();
        ScriptInterpreter interpreter = new ScriptInterpreter(() -> { });
        StandardLibrary.declareIn(interpreter.getGlobals(), new ScriptConsole((level, text) -> written.append(text).append(';')));
        interpreter.run(ScriptParser.parse(source));
        return written.toString();
    }

    @ParameterizedTest(name = "{0}")
    @DisplayName("does what scripts expect of it")
    @CsvSource(delimiter = '|', value = {
        "let f = (x) => { if (x) { return 1; } return 2; }; log(f(true), f(false)) | 1 2;",
        "let f = () => { for (let i = 0; i < 5; i++) { while (true) { return i; } } }; log(f()); log(9) | 0;9;",
        "let i = 5; do { i++; if (i == 6) continue; } while (i < 3); log(i) | 6;",
        "let a = [1, 2]; a[0] = 9; a[2] = 3; a[1] += 5; log(a.join()) | 9,7,3;",
        "let o = {n: 1}; o['k'] = 4; o.n -= 3; log(o.n, o.k) | -2 4;",
        "let f = () => { try { return 1; } finally { log(0); } }; log(f()) | 0;1;",
        "try { missing(); } catch (e) { log(e); } | 'missing' is not defined;",
        "let make = () => { let n = 0; return () => { n++; return n; }; }; let c = make(); c(); log(c()) | 2;"
    }, quoteCharacter = '\0')
    void evaluates(String source, String written) throws ScriptSyntaxException
    {
        assertEquals(written, run(source));
    }

    @Test
    @DisplayName("takes scripts of any length")
    void longScript() throws ScriptSyntaxException
    {
        String source = IntStream.range(0, 20_000).mapToObj(number -> "let v" + number + " = " + number + ";").collect(Collectors.joining("\n"));

        assertEquals("19999;", run(source + "\nlog(v19999);"));
    }

    @Test
    @DisplayName("names the line of a mistake")
    void mistakes()
    {
        assertEquals("Line 2: 'c' is a constant and cannot be assigned", assertThrows(ScriptException.class, () -> run("const c = 1;\nc = 2;")).describe());
        assertEquals("Line 2, column 5: the text is not closed", assertThrows(ScriptSyntaxException.class, () -> run("log(1);\nlog('open);")).getMessage());
    }
}
