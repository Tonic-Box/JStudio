package com.tonic.service;

import com.tonic.yabr.renamer.exception.RenameException;
import lombok.Getter;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/** Thrown when nothing stands against a rename but that classes it may concern are in neither the project nor its libraries. */
@Getter
public final class MissingClassesException extends RenameException
{

    private static final int SHOWN = 5;

    /** The internal names of the missing classes, sorted. */
    private final List<String> classNames;

    MissingClassesException(Collection<String> classNames)
    {
        super(describe(classNames));
        this.classNames = classNames.stream().sorted().collect(Collectors.toUnmodifiableList());
    }

    private static String describe(Collection<String> classNames)
    {
        String shown = classNames.stream().sorted().limit(SHOWN).map(name -> name.replace('/', '.')).collect(Collectors.joining(", "));
        int more = classNames.size() - SHOWN;
        return "The rename may concern classes that are in neither the project nor its libraries: " + shown + (more > 0 ? " and " + more + " more" : "");
    }
}
