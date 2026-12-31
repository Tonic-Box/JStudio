package com.tonic.service;

import com.tonic.model.ProjectModel;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The jars and directories a project looks classes up in that it does not have itself. */
public final class ProjectLibraries
{

    private ProjectLibraries()
    {
    }

    /**
     * Picks the libraries that are there, logging the others.
     *
     * @param libraries the jars and directories
     * @return those that exist
     */
    public static List<File> existing(List<File> libraries)
    {
        List<File> found = new ArrayList<>();
        for (File library : libraries)
        {
            if (library.exists())
            {
                found.add(library);
            }
            else
            {
                ConsoleLogService.getInstance().warn("The library " + library.getPath() + " was not found, so its classes are missing");
            }
        }
        return found;
    }

    /**
     * Gives a project that was just read its libraries, or leaves it without any when one cannot be read.
     *
     * @param project the project, which nobody else uses yet
     * @param libraries the jars and directories
     */
    static void open(ProjectModel project, List<File> libraries)
    {
        List<File> found = existing(libraries);
        if (found.isEmpty())
        {
            return;
        }
        try
        {
            project.setLibraries(found);
            project.takeChanges();
        }
        catch (IOException e)
        {
            ConsoleLogService.getInstance().error("The project is open without its libraries: " + e.getMessage());
        }
    }
}
