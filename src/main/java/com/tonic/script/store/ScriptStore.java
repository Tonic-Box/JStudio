package com.tonic.script.store;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.tonic.script.run.ScriptLanguage;
import com.tonic.service.ConsoleLogService;
import com.tonic.util.Failures;
import com.tonic.util.SafeFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Saves and loads scripts. A script is kept as JSON with its name and language, or as a plain .js or .groovy file. The user's own ones are in .yabr/scripts below the home directory. */
public final class ScriptStore
{

    /** The extensions of the files scripts are kept in, the preferred one first. */
    public static final List<String> EXTENSIONS = List.of("yabr-script", "jstudio-script", "groovy", "js");

    private static final Map<String, ScriptLanguage> PLAIN = Map.of("groovy", ScriptLanguage.GROOVY, "js", ScriptLanguage.JSTUDIO);
    private static final Path USER_DIRECTORY = Path.of(System.getProperty("user.home"), ".yabr", "scripts");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    private ScriptStore()
    {
    }

    /**
     * Returns the directory of the user's scripts.
     *
     * @return the directory, which may not exist yet
     */
    public static Path getUserDirectory()
    {
        return USER_DIRECTORY;
    }

    /**
     * Loads a script.
     *
     * @param file the file
     * @return the script
     * @throws IOException if the file cannot be read or holds no script
     */
    public static Script load(Path file) throws IOException
    {
        Script script = parse(file.getFileName().toString(), Files.readString(file, StandardCharsets.UTF_8));
        script.setFile(file);
        return script;
    }

    /**
     * Reads a script from the text of a file.
     *
     * @param fileName the name of the file, whose extension says how the script is kept in it
     * @param text the text
     * @return the script, which belongs to no file yet
     * @throws IOException if the text holds no script
     */
    public static Script parse(String fileName, String text) throws IOException
    {
        ScriptLanguage plain = PLAIN.get(extensionOf(fileName));
        if (plain == null)
        {
            return parseJson(fileName, text);
        }
        String name = Script.header(text, "name");
        return new Script(name != null ? name : fileName.substring(0, fileName.lastIndexOf('.')), plain, text);
    }

    private static Script parseJson(String fileName, String text) throws IOException
    {
        try
        {
            JsonObject json = GSON.fromJson(text, JsonObject.class);
            String content = json == null ? null : textOf(json, "script", null);
            if (content == null)
            {
                throw new IOException(fileName + " holds no script");
            }
            ScriptLanguage language = ScriptLanguage.named(textOf(json, "language", null));
            Script script = new Script(textOf(json, "name", fileName), language != null ? language : ScriptLanguage.JSTUDIO, content);
            script.setDescription(textOf(json, "description", ""));
            return script;
        }
        catch (JsonParseException e)
        {
            throw new IOException(fileName + " is no script file: " + Failures.describe(e), e);
        }
    }

    private static String textOf(JsonObject json, String name, String otherwise)
    {
        JsonElement value = json.get(name);
        return value == null || !value.isJsonPrimitive() ? otherwise : value.getAsString();
    }

    /**
     * Says whether a file is a script, going by its name.
     *
     * @param fileName the name of the file
     * @return whether it has one of the extensions of scripts
     */
    public static boolean isScript(String fileName)
    {
        return fileName.indexOf('.') >= 0 && EXTENSIONS.contains(extensionOf(fileName));
    }

    private static String extensionOf(Path file)
    {
        return extensionOf(file.getFileName().toString());
    }

    private static String extensionOf(String fileName)
    {
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * Saves a script to a file of the user's choice, which it belongs to from then on. A .js or .groovy file holds only the source.
     *
     * @param script the script
     * @param file the file to create or replace
     * @throws IOException if the file cannot be written
     */
    public static void save(Script script, Path file) throws IOException
    {
        String text = PLAIN.containsKey(extensionOf(file)) ? script.getContent() : toJson(script);
        SafeFiles.write(file, out -> out.write(text.getBytes(StandardCharsets.UTF_8)));
        script.setFile(file);
        script.markSaved();
    }

    /**
     * Saves a script where it belongs: to its file when that is not one of the user's scripts, and otherwise as one of them.
     *
     * @param script the script
     * @throws IOException if the file cannot be written
     */
    public static void save(Script script) throws IOException
    {
        if (script.getFile() != null && !isUserScript(script))
        {
            save(script, script.getFile());
        }
        else
        {
            saveUserScript(script);
        }
    }

    /**
     * Says whether a script is kept with the user's scripts.
     *
     * @param script the script
     * @return whether its file is in their directory
     */
    public static boolean isUserScript(Script script)
    {
        return script.getFile() != null && USER_DIRECTORY.equals(script.getFile().getParent());
    }

    private static String toJson(Script script)
    {
        JsonObject json = new JsonObject();
        json.addProperty("name", script.getName());
        json.addProperty("description", script.getDescription());
        json.addProperty("language", script.getLanguage().name().toLowerCase(Locale.ROOT));
        json.addProperty("script", script.getContent());
        return GSON.toJson(json) + "\n";
    }

    /**
     * Loads the user's scripts. What cannot be read is reported in the console and left out.
     *
     * @return the scripts by name
     */
    public static List<Script> loadUserScripts()
    {
        return loadAll(USER_DIRECTORY);
    }

    static List<Script> loadAll(Path directory)
    {
        List<Script> scripts = new ArrayList<>();
        if (!Files.isDirectory(directory))
        {
            return scripts;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, file -> isScript(file.getFileName().toString()) && Files.isRegularFile(file)))
        {
            for (Path file : files)
            {
                try
                {
                    scripts.add(load(file));
                }
                catch (IOException e)
                {
                    ConsoleLogService.getInstance().error("The script " + file + " could not be read: " + Failures.describe(e));
                }
            }
        }
        catch (IOException e)
        {
            ConsoleLogService.getInstance().error("The scripts in " + directory + " could not be listed: " + Failures.describe(e));
        }
        scripts.sort(Comparator.comparing(Script::getName, String.CASE_INSENSITIVE_ORDER));
        return scripts;
    }

    /**
     * Saves one of the user's scripts, in place of the one of the same name and of the file it was in before.
     *
     * @param script the script
     * @throws IOException if a file cannot be written
     */
    public static void saveUserScript(Script script) throws IOException
    {
        saveIn(USER_DIRECTORY, script);
    }

    static void saveIn(Path directory, Script script) throws IOException
    {
        List<Path> replaced = new ArrayList<>(filesOf(directory, script.getName()));
        if (script.getFile() != null && directory.equals(script.getFile().getParent()) && !replaced.contains(script.getFile()))
        {
            replaced.add(script.getFile());
        }
        Path file = replaced.stream().filter(each -> PLAIN.get(extensionOf(each)) == script.getLanguage()).findFirst().orElse(fileFor(directory, script.getName()));
        save(script, file);
        for (Path each : replaced)
        {
            if (!each.equals(file))
            {
                Files.deleteIfExists(each);
            }
        }
    }

    private static List<Path> filesOf(Path directory, String name)
    {
        return loadAll(directory).stream().filter(script -> name.equals(script.getName())).map(Script::getFile).collect(Collectors.toList());
    }

    private static Path fileFor(Path directory, String name)
    {
        return directory.resolve(name.replaceAll("[^a-zA-Z0-9_-]", "_") + "-" + String.format("%08x", name.hashCode()) + "." + EXTENSIONS.get(0));
    }
}
