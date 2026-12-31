package com.tonic.cli;

import com.tonic.cli.output.ErrorLog;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.LogLevel;
import com.tonic.util.Failures;
import picocli.CommandLine;

/** The headless command-line entry point: exit code 0 is success, 1 a failed plugin or target, 2 input the command cannot work with. */
public final class HeadlessRunner
{

    private HeadlessRunner()
    {
    }

    /**
     * Runs the command line and exits the JVM with its exit code.
     *
     * @param args the command-line arguments
     */
    public static void main(String[] args)
    {
        ConsoleLogService.getInstance().addListener((level, message) ->
        {
            if (level.compareTo(LogLevel.WARN) >= 0)
            {
                ErrorLog.write(level, message);
            }
        });
        System.exit(run(args));
    }

    static int run(String... args)
    {
        return new CommandLine(new JStudioCLI()).setCaseInsensitiveEnumValuesAllowed(true).setExecutionExceptionHandler((failure, command, parsed) ->
        {
            System.err.println("Error: " + Failures.describe(failure));
            return failure instanceof InvalidInputException ? CommandLine.ExitCode.USAGE : CommandLine.ExitCode.SOFTWARE;
        }).execute(args);
    }
}
