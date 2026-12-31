package com.tonic.cli.commands;

import com.tonic.cli.InvalidInputException;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.util.Failures;
import picocli.CommandLine.Parameters;

import java.io.File;
import java.io.IOException;

/** The target of a command that looks into one. */
final class TargetFile
{

    @Parameters(index = "0", paramLabel = "<target>", description = "Target JAR file, class file, or directory")
    private File file;

    ProjectModel read() throws InvalidInputException
    {
        InvalidInputException.requireExisting("Target", file);
        try
        {
            return ProjectService.getInstance().read(file, ProjectService.ProgressCallback.NONE);
        }
        catch (IOException | RuntimeException e)
        {
            throw new InvalidInputException(file + " could not be read: " + Failures.describe(e));
        }
    }

    static ClassEntryModel requireClass(ProjectModel project, String className) throws InvalidInputException
    {
        ClassEntryModel entry = project.findClassByName(className);
        if (entry == null)
        {
            throw new InvalidInputException("Class not found: " + className);
        }
        return entry;
    }
}
