package com.tonic.cli.repl;

import com.tonic.cli.output.ErrorLog;
import com.tonic.cli.output.ProjectInfo;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.context.MapPluginConfig;
import com.tonic.plugin.context.PluginContextImpl;
import com.tonic.plugin.context.PluginLoggerImpl;
import com.tonic.plugin.context.ScriptVariables;
import com.tonic.service.ProjectService;
import com.tonic.util.Failures;
import groovy.lang.Binding;
import groovy.lang.GroovyShell;
import org.jline.reader.EndOfFileException;
import org.jline.reader.LineReader;
import org.jline.reader.LineReaderBuilder;
import org.jline.reader.UserInterruptException;
import org.jline.reader.impl.history.DefaultHistory;
import org.jline.terminal.Terminal;
import org.jline.terminal.TerminalBuilder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;

/** The interactive Groovy REPL over a loaded project, with colon-prefixed commands and project objects bound as script variables. */
public class REPLMode
{

    private static final String NAME = "repl";
    private static final String HELP = String.join("\n",
            "Commands:",
            "  :load <path>      Load JAR/class file/directory",
            "  :classes [part]   List classes, all or those whose name contains the part",
            "  :methods <class>  List methods of a class",
            "  :info <class>     Show class details",
            "  :run <script>     Execute script file",
            "  :stats            Show project statistics",
            "  :clear            Clear screen",
            "  :help             Show this help",
            "  :quit             Exit REPL",
            "",
            "Available variables:",
            "  project   - ProjectApi for class/method access",
            "  analysis  - AnalysisApi for call graph, patterns, etc.",
            "  yabr      - YabrAccess for raw bytecode access",
            "  results   - ResultCollector for findings",
            "  log       - PluginLogger, which writes to standard error",
            "  context   - PluginContext, which holds all of these",
            "",
            "Example:",
            "  project.classes.each { println it.name }");

    private ProjectModel project;
    private final Binding binding = new Binding();
    private final GroovyShell shell = new GroovyShell(binding);
    private final LineReader reader;
    private boolean running;

    /**
     * Opens the system terminal and a Groovy shell with an empty binding.
     *
     * @throws IOException if the terminal cannot be opened
     */
    public REPLMode() throws IOException
    {
        this(TerminalBuilder.builder().system(true).build());
    }

    REPLMode(Terminal terminal)
    {
        reader = LineReaderBuilder.builder().terminal(terminal).history(new DefaultHistory()).build();
    }

    /** Prints the startup banner to standard output. */
    public void printBanner()
    {
        System.out.println("+=============================================================+");
        System.out.println("|           JStudio Interactive REPL                          |");
        System.out.println("|   Java Bytecode Analysis and Transformation Tool            |");
        System.out.println("+=============================================================+");
        System.out.println();
        System.out.println("Type :help for available commands, :quit to exit");
        System.out.println();
    }

    /**
     * Loads a jar, zip, class file or directory as the current project and rebinds the script variables to it.
     *
     * @param file the target to load
     * @throws IOException if the file is of another kind or cannot be read
     */
    public void loadTarget(File file) throws IOException
    {
        ProjectModel loaded = ProjectService.getInstance().load(file, ProjectService.ProgressCallback.NONE);
        project = loaded;
        ScriptVariables.bind(binding, new PluginContextImpl(NAME, () -> loaded, new PluginLoggerImpl(NAME, ErrorLog::write, false), MapPluginConfig.load(NAME, Map.of()), null));
        System.out.println("Loaded: " + file.getName() + " (" + project.getClassCount() + " classes)");
    }

    /**
     * Reads and runs lines until quit or end of input (Ctrl-D), then closes the terminal. Ctrl-C discards the current line, lines starting with a colon are commands, the rest are Groovy, and whatever fails is reported without ending the loop.
     *
     * @param initScript a Groovy script to run before the first prompt, or null
     */
    public void run(File initScript)
    {
        running = true;
        if (initScript != null)
        {
            attempt(() -> evaluate(Files.readString(initScript.toPath(), StandardCharsets.UTF_8)));
        }
        while (running)
        {
            try
            {
                String line = reader.readLine("jstudio> ").trim();
                attempt(() -> execute(line));
            }
            catch (UserInterruptException e)
            {
                continue;
            }
            catch (EndOfFileException e)
            {
                break;
            }
        }

        System.out.println("Goodbye!");
        try
        {
            reader.getTerminal().close();
        }
        catch (IOException e)
        {
            System.err.println("Could not close the terminal: " + e.getMessage());
        }
    }

    private static void attempt(Step step)
    {
        try
        {
            step.run();
        }
        catch (Throwable failure)
        {
            System.err.println("Error: " + Failures.describe(failure));
        }
    }

    private void execute(String line) throws IOException
    {
        if (line.startsWith(":"))
        {
            handleCommand(line);
        }
        else if (!line.isEmpty())
        {
            evaluate(line);
        }
    }

    private void evaluate(String code)
    {
        Object result = shell.evaluate(code);
        if (result != null)
        {
            System.out.println("=> " + result);
        }
    }

    private void handleCommand(String line) throws IOException
    {
        String[] parts = line.substring(1).split("\\s+", 2);
        String argument = parts.length > 1 ? parts[1] : "";

        switch (parts[0].toLowerCase(Locale.ROOT))
        {
            case "help":
            case "h":
                System.out.println(HELP);
                break;
            case "quit":
            case "q":
            case "exit":
                running = false;
                break;
            case "load":
            case "l":
                loadTarget(new File(argument));
                break;
            case "classes":
            case "cls":
                System.out.print(info().classNames(argument));
                break;
            case "methods":
            case "m":
                for (MethodEntryModel method : findClass(argument).getMethods())
                {
                    System.out.println("  " + method.getDisplaySignature());
                }
                break;
            case "info":
            case "i":
                System.out.print(info().describe(findClass(argument), true, true, false));
                break;
            case "run":
            case "r":
                evaluate(Files.readString(new File(argument).toPath(), StandardCharsets.UTF_8));
                break;
            case "stats":
                System.out.print(info().statistics(false));
                break;
            case "clear":
                System.out.print("\033[H\033[2J");
                System.out.flush();
                break;
            default:
                throw new IllegalArgumentException("Unknown command: " + parts[0] + ". Type :help for available commands.");
        }
    }

    private ProjectInfo info()
    {
        if (project == null)
        {
            throw new IllegalStateException("No project loaded. Use :load <path>");
        }
        return new ProjectInfo(project);
    }

    private ClassEntryModel findClass(String name)
    {
        info();
        ClassEntryModel entry = project.findClassByName(name);
        if (entry == null)
        {
            throw new IllegalArgumentException("Class not found: " + name);
        }
        return entry;
    }

    @FunctionalInterface
    private interface Step
    {
        void run() throws IOException;
    }
}
