package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.output.ProjectInfo;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

import java.util.concurrent.Callable;

/** The info command: prints statistics, a package overview, or one class's fields and methods for a target. */
@Command(
        name = "info",
        description = "Display information about a target",
        mixinStandardHelpOptions = true
)
public class InfoCommand implements Callable<Integer>
{

    @Mixin
    private TargetFile target;

    @Option(names = {"-c", "--class"}, description = "Show the details of this class")
    private String className;

    @Option(names = {"-m", "--methods"}, description = "With --class, list only the methods")
    private boolean onlyMethods;

    @Option(names = {"-f", "--fields"}, description = "With --class, list only the fields")
    private boolean onlyFields;

    @Option(names = {"--stats"}, description = "Show only how many packages, classes, methods and fields there are")
    private boolean onlyStatistics;

    @Option(names = {"--json"}, description = "Output as JSON")
    private boolean json;

    @Override
    public Integer call() throws InvalidInputException
    {
        ProjectModel project = target.read();
        ProjectInfo info = new ProjectInfo(project);
        if (onlyStatistics)
        {
            System.out.print(info.statistics(json));
        }
        else if (className != null)
        {
            ClassEntryModel entry = TargetFile.requireClass(project, className);
            System.out.print(info.describe(entry, onlyFields || !onlyMethods, onlyMethods || !onlyFields, json));
        }
        else
        {
            System.out.print(info.overview(json));
        }
        return ExitCode.OK;
    }
}
