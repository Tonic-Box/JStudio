package com.tonic.cli;

import com.tonic.cli.commands.BatchCommand;
import com.tonic.cli.commands.DecompileCommand;
import com.tonic.cli.commands.InfoCommand;
import com.tonic.cli.commands.QueryCommand;
import com.tonic.cli.commands.ReplCommand;
import com.tonic.cli.commands.RunCommand;
import com.tonic.ui.JStudio;
import picocli.CommandLine;
import picocli.CommandLine.Command;

/** The top-level jstudio command; with no subcommand it prints its usage. */
@Command(
        name = "jstudio",
        mixinStandardHelpOptions = true,
        version = "JStudio " + JStudio.APP_VERSION,
        description = "Java bytecode analysis and transformation",
        footer = {"", "Use 'jstudio <command> --help' for the options of a command.", "Exit codes: 0 success, 1 a plugin or target failed, 2 input the command cannot work with."},
        subcommands =
                {
                        RunCommand.class,
                        ReplCommand.class,
                        BatchCommand.class,
                        InfoCommand.class,
                        DecompileCommand.class,
                        QueryCommand.class,
                        CommandLine.HelpCommand.class
                }
)
public class JStudioCLI implements Runnable
{

    @Override
    public void run()
    {
        CommandLine.usage(this, System.out);
    }
}
