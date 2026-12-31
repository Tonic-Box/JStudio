package com.tonic.util;

import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;

/** Words failures for the user. */
public final class Failures
{

    private Failures()
    {
    }

    /**
     * Describes a failure in one text.
     *
     * @param failure the failure
     * @return its message, completed where that is only the name of a file or class, or its type when it has no message
     */
    public static String describe(Throwable failure)
    {
        String type = failure.getClass().getSimpleName();
        String message = failure.getMessage();
        if (message == null || message.isBlank())
        {
            return type;
        }
        if (failure instanceof FileSystemException && ((FileSystemException) failure).getReason() == null)
        {
            return message + problemOf((FileSystemException) failure);
        }
        return failure instanceof LinkageError || failure instanceof ReflectiveOperationException ? type + ": " + message : message;
    }

    private static String problemOf(FileSystemException failure)
    {
        if (failure instanceof NoSuchFileException)
        {
            return " does not exist.";
        }
        if (failure instanceof AccessDeniedException)
        {
            return ": access is denied.";
        }
        if (failure instanceof FileAlreadyExistsException)
        {
            return " already exists.";
        }
        if (failure instanceof DirectoryNotEmptyException)
        {
            return " is not empty.";
        }
        return failure instanceof NotDirectoryException ? " is not a folder." : ": " + failure.getClass().getSimpleName();
    }
}
