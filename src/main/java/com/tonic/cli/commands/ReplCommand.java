package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.repl.REPLMode;
import com.tonic.util.Failures;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.Callable;

/** The repl command: starts the interactive REPL, optionally preloading a target and running an init script. */
@Command(
        name = "repl",
        description = "Start interactive REPL mode for bytecode exploration",
        mixinStandardHelpOptions = true
)
public class ReplCommand implements Callable<Integer>
{

    @Parameters(index = "0", arity = "0..1", description = "JAR file, class file, or directory to preload")
    private File target;

    @Option(names = {"-s", "--script"}, description = "Groovy script to execute before the first prompt")
    private File initScript;

    @Option(names = {"--no-banner"}, description = "Skip the startup banner")
    private boolean noBanner;

    @Override
    public Integer call() throws InvalidInputException, IOException
    {
        if (target != null)
        {
            InvalidInputException.requireExisting("Target", target);
        }
        if (initScript != null)
        {
            InvalidInputException.requireExisting("Script", initScript);
        }
        REPLMode repl = new REPLMode();
        if (!noBanner)
        {
            repl.printBanner();
        }
        if (target != null)
        {
            try
            {
                repl.loadTarget(target);
            }
            catch (IOException | RuntimeException e)
            {
                throw new InvalidInputException(target + " could not be read: " + Failures.describe(e));
            }
        }
        repl.run(initScript);
        return ExitCode.OK;
    }
}
