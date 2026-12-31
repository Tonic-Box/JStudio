package com.tonic.cli;

import java.io.File;

/** A command that cannot run with what it was given; the command line answers it with exit code 2. */
public final class InvalidInputException extends Exception
{

    /**
     * Creates the exception.
     *
     * @param message what is wrong with the input
     */
    public InvalidInputException(String message)
    {
        super(message);
    }

    /**
     * Requires a file or directory to exist.
     *
     * @param role what the file is to the command, to start the message with
     * @param file the file
     * @throws InvalidInputException if it does not exist
     */
    public static void requireExisting(String role, File file) throws InvalidInputException
    {
        if (!file.exists())
        {
            throw new InvalidInputException(role + " not found: " + file);
        }
    }
}
