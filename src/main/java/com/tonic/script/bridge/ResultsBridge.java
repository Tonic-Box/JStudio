package com.tonic.script.bridge;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.Failures;
import com.tonic.util.SafeFiles;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Collects what a script finds, sorts it and writes it to files. */
public final class ResultsBridge extends AbstractBridge
{

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create();
    private static final int WIDEST_COLUMN = 50;
    private static final int DEEPEST_NESTING = 100;

    private final List<ScriptValue> findings = new ArrayList<>();
    private final ScriptConsole console;
    private final File folder;
    private final boolean confined;

    /**
     * Creates the bridge.
     *
     * @param console where written files are named
     * @param folder where files with a relative name go, or null for the working directory
     * @param confined whether files may only be written below the folder
     */
    public ResultsBridge(ScriptConsole console, File folder, boolean confined)
    {
        super("results");
        this.console = console;
        this.folder = folder == null ? new File("") : folder;
        this.confined = confined;
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("add", finding ->
        {
            findings.add(finding);
            return findings.size();
        });
        object.function("count", findings::size);
        object.function("clear", () ->
        {
            findings.clear();
            return null;
        });
        object.function("all", () -> List.copyOf(findings));
        object.function("filter", this::filter);
        object.function("groupBy", this::groupBy);
        object.function("sortBy", this::sortBy);
        object.function("unique", this::unique);
        object.function("summary", this::summarize);
        object.function("toTable", () -> toTable(findings.size()));
        object.function("exportJson", path -> write(path, GSON.toJson(toJson(ScriptValue.of(findings), 0)) + "\n"));
        object.function("exportCsv", path -> write(path, toCsv()));
    }

    /** @return the findings, in the order they were added */
    public List<ScriptValue> getFindings()
    {
        return Collections.unmodifiableList(findings);
    }

    private List<ScriptValue> filter(ScriptValue test)
    {
        ScriptFunction keeps = test.asFunction();
        return IntStream.range(0, findings.size()).filter(index -> keeps.callWith(findings.get(index), index).asBoolean()).mapToObj(findings::get).collect(Collectors.toList());
    }

    private Map<String, List<ScriptValue>> groupBy(ScriptValue key)
    {
        ScriptFunction keyOf = key.asFunction();
        return findings.stream().collect(Collectors.groupingBy(finding -> keyOf.callWith(finding).asString(), LinkedHashMap::new, Collectors.toList()));
    }

    private List<ScriptValue> sortBy(ScriptValue key)
    {
        ScriptFunction keyOf = key.asFunction();
        Map<Integer, ScriptValue> keys = new LinkedHashMap<>();
        IntStream.range(0, findings.size()).forEach(index -> keys.put(index, keyOf.callWith(findings.get(index))));
        return keys.entrySet().stream().sorted((first, second) -> compare(first.getValue(), second.getValue())).map(entry -> findings.get(entry.getKey())).collect(Collectors.toList());
    }

    private static int compare(ScriptValue first, ScriptValue second)
    {
        boolean numbers = first.isNumber() && second.isNumber();
        return numbers ? Double.compare(first.asNumber(), second.asNumber()) : first.asString().compareTo(second.asString());
    }

    private List<ScriptValue> unique(ScriptValue key)
    {
        ScriptFunction keyOf = key.asFunction();
        Set<String> seen = new HashSet<>();
        return findings.stream().filter(finding -> seen.add(keyOf.callWith(finding).asString())).collect(Collectors.toList());
    }

    private ScriptObject summarize()
    {
        Map<String, Integer> types = new TreeMap<>();
        findings.forEach(finding -> types.merge(finding.isObject() && finding.asObject().has("type") ? finding.asObject().get("type").asString() : "unknown", 1, Integer::sum));
        return new ScriptObject().value("total", findings.size()).value("byType", types);
    }

    /**
     * Lays the first findings out as a table.
     *
     * @param limit how many to show
     * @return the table, one line per finding
     */
    public String toTable(int limit)
    {
        if (findings.isEmpty())
        {
            return "(no results)";
        }

        List<ScriptValue> shown = findings.subList(0, Math.min(limit, findings.size()));
        List<String> columns = columnsOf(shown);
        List<List<String>> rows = new ArrayList<>();
        rows.add(columns);
        shown.forEach(finding -> rows.add(columns.stream().map(column -> shorten(cell(finding, column))).collect(Collectors.toList())));
        List<Integer> widths = IntStream.range(0, columns.size()).mapToObj(column -> rows.stream().mapToInt(row -> row.get(column).length()).max().orElse(0)).collect(Collectors.toList());
        rows.add(1, widths.stream().map("-"::repeat).collect(Collectors.toList()));
        return rows.stream().map(row -> IntStream.range(0, row.size()).mapToObj(column -> row.get(column) + " ".repeat(widths.get(column) - row.get(column).length())).collect(Collectors.joining(" | ")).stripTrailing()).collect(Collectors.joining("\n"));
    }

    private static List<String> columnsOf(List<ScriptValue> shown)
    {
        List<String> columns = shown.stream().filter(ScriptValue::isObject).flatMap(finding -> finding.asObject().names().stream().filter(name -> !finding.asObject().get(name).isFunction())).distinct().collect(Collectors.toList());
        if (columns.isEmpty() || !shown.stream().allMatch(ScriptValue::isObject))
        {
            columns.add("value");
        }
        return columns;
    }

    private static String cell(ScriptValue finding, String column)
    {
        ScriptValue value = !finding.isObject() ? column.equals("value") ? finding : ScriptValue.NULL : finding.asObject().get(column);
        return value.isNull() ? "" : value.asString();
    }

    private static String shorten(String text)
    {
        String line = text.replaceAll("\\s+", " ");
        return line.length() <= WIDEST_COLUMN ? line : line.substring(0, WIDEST_COLUMN - 3) + "...";
    }

    private String toCsv()
    {
        List<String> columns = columnsOf(findings);
        List<List<String>> rows = new ArrayList<>();
        rows.add(columns);
        findings.forEach(finding -> rows.add(columns.stream().map(column -> cell(finding, column)).collect(Collectors.toList())));
        return rows.stream().map(row -> row.stream().map(ResultsBridge::quote).collect(Collectors.joining(","))).collect(Collectors.joining("\n", "", "\n"));
    }

    private static String quote(String text)
    {
        return text.matches("[^\",\r\n]*") ? text : "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static JsonElement toJson(ScriptValue value, int depth)
    {
        if (depth > DEEPEST_NESTING)
        {
            throw new ScriptException("The findings are nested too deeply to be written, perhaps because one contains itself");
        }
        switch (value.getType())
        {
            case NULL:
            case FUNCTION:
                return JsonNull.INSTANCE;
            case BOOLEAN:
                return new JsonPrimitive(value.asBoolean());
            case NUMBER:
                return Double.isFinite(value.asNumber()) ? new JsonPrimitive(value.asExactNumber()) : new JsonPrimitive(value.asString());
            case ARRAY:
                JsonArray array = new JsonArray();
                value.asArray().forEach(element -> array.add(toJson(element, depth + 1)));
                return array;
            case OBJECT:
                return toJson(value.asObject(), depth);
            default:
                return new JsonPrimitive(value.asString());
        }
    }

    private static JsonObject toJson(ScriptObject object, int depth)
    {
        JsonObject json = new JsonObject();
        for (String name : object.names())
        {
            ScriptValue member = object.get(name);
            boolean plain = !member.isFunction() && !member.isObject() && !member.isArray();
            if (plain || object.getOrigin() == null && !member.isFunction())
            {
                json.add(name, toJson(member, depth + 1));
            }
        }
        return json;
    }

    private String write(ScriptValue path, String text)
    {
        Path directory = folder.toPath().toAbsolutePath().normalize();
        Path file = directory.resolve(path.asString()).normalize();
        if (confined && !file.startsWith(directory))
        {
            throw new ScriptException("This script may only write files below " + directory);
        }
        try
        {
            SafeFiles.write(file, out -> out.write(text.getBytes(StandardCharsets.UTF_8)));
        }
        catch (IOException e)
        {
            throw new ScriptException("The findings could not be written to " + file + ": " + Failures.describe(e));
        }
        console.info("Wrote " + findings.size() + " findings to " + file);
        return file.toString();
    }
}
