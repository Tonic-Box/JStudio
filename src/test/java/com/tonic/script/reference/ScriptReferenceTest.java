package com.tonic.script.reference;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.tonic.model.ProjectModel;
import com.tonic.script.ScriptFixture;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.run.ScriptLanguage;
import com.tonic.script.run.ScriptOutcome;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("the script reference")
class ScriptReferenceTest
{

    private static final Pattern SNIPPET = Pattern.compile("(?ms)^```(\\w+)\\n(.*?)^```$");
    private static final Pattern FUNCTION_TABLE = Pattern.compile("(?m)^\\| Function \\|.*\\n\\|---.*\\n((?:\\|.*\\n)+)");
    private static final Pattern FUNCTION = Pattern.compile("`(\\w+)(?:\\([^`]*\\))?`");

    @Test
    @DisplayName("holds only examples that work")
    void examplesRun(@TempDir Path folder) throws Exception
    {
        for (ScriptReferencePage page : ScriptReference.getPages())
        {
            Matcher snippet = SNIPPET.matcher(page.getText());
            for (int number = 1; snippet.find(); number++)
            {
                ScriptFixture fixture = new ScriptFixture(folder, "Service", "@Deprecated public class Service implements Runnable { static boolean DEBUG = true; int count = 2 * 3; @Deprecated public String process(String name) { if (DEBUG) { System.out.println(\"select a from b\"); } String text = (String) (Object) name.trim(); return text.toLowerCase(); } public void run() { process(\"x\"); } int twice(int by) { return by * 2; } String none() { return null; } }");

                ScriptOutcome outcome = fixture.run("groovy".equals(snippet.group(1)) ? ScriptLanguage.GROOVY : ScriptLanguage.JSTUDIO, snippet.group(2));

                assertEquals(ScriptOutcome.Ending.FINISHED, outcome.getEnding(), page + ", example " + number + ": " + fixture.getOutput());
                assertEquals(0, outcome.getRefusals(), page + ", example " + number + ": " + fixture.getOutput());
            }
        }
    }

    @Test
    @DisplayName("describes every function a helper has and no other")
    void functionsAreDescribed()
    {
        ScriptHelpers helpers = new ScriptHelpers(new ProjectModel(), null, new ScriptConsole((level, text) -> { }), null, true);
        for (ScriptReferencePage page : ScriptReference.getPages())
        {
            Matcher table = FUNCTION_TABLE.matcher(page.getText());
            ScriptObject helper = page.getName().equals("factory") ? helpers.getObjects().get("ast").asObject().get("factory").asObject() : !helpers.getObjects().containsKey(page.getName()) || page.getName().equals("live") ? null : helpers.getObjects().get(page.getName()).asObject();
            if (helper != null && table.find())
            {
                Set<String> described = table.group(1).lines().map(row -> row.split("\\|")[1]).flatMap(cell -> FUNCTION.matcher(cell).results()).map(result -> result.group(1)).collect(Collectors.toCollection(TreeSet::new));

                assertEquals(new TreeSet<>(helper.names()), described, page.getTitle().toLowerCase(Locale.ROOT));
            }
        }
    }
}
