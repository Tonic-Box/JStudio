package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.cli.output.ReservedOutput;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ClassSources;
import com.tonic.service.ProjectService;
import com.tonic.service.run.SourceExporter;
import picocli.CommandLine.Command;
import picocli.CommandLine.ExitCode;
import picocli.CommandLine.Mixin;
import picocli.CommandLine.Option;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/** The decompile command: writes the source of a target's classes to a folder, a zip or standard output. */
@Command(
        name = "decompile",
        description = "Write the source of a target's classes",
        mixinStandardHelpOptions = true
)
public class DecompileCommand implements Callable<Integer>
{

    @Mixin
    private TargetFile target;

    @Option(names = {"-c", "--class"}, paramLabel = "<class>", description = "Only this class; can be given several times")
    private List<String> classNames = List.of();

    @Option(names = {"-o", "--output"}, paramLabel = "<folder or zip>", description = "Write one file per class to this folder, or to a zip if the name ends with .zip; without it, the source of the named classes is printed")
    private File output;

    @Override
    public Integer call() throws Exception
    {
        try (ReservedOutput standardOutput = new ReservedOutput())
        {
            ProjectModel project = target.read();
            List<ClassEntryModel> classes = new ArrayList<>();
            for (String className : classNames)
            {
                classes.add(TargetFile.requireClass(project, className));
            }
            if (classes.isEmpty())
            {
                classes.addAll(project.getUserClasses());
            }
            if (output != null)
            {
                return writeFiles(classes);
            }

            if (classNames.isEmpty() && classes.size() != 1)
            {
                throw new InvalidInputException("The target has " + classes.size() + " classes: name some with --class, or a folder or zip with --output");
            }
            for (ClassEntryModel entry : classes)
            {
                standardOutput.print(ClassSources.of(entry).getText());
            }
            return ExitCode.OK;
        }
    }

    private int writeFiles(List<ClassEntryModel> classes) throws Exception
    {
        SourceExporter.Outcome outcome = SourceExporter.export(classes, output, ProjectService.ProgressCallback.NONE);
        outcome.getFailures().forEach((className, reason) -> System.err.println("Error: " + className + ": " + reason));
        System.err.println(outcome.getWritten() + " source files written to " + output);
        return outcome.getFailures().isEmpty() ? ExitCode.OK : ExitCode.SOFTWARE;
    }
}
