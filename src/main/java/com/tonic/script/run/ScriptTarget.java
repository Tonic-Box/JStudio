package com.tonic.script.run;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import java.util.List;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

/** The code a script's handlers are called for. */
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class ScriptTarget
{

    private final ClassEntryModel type;
    private final MethodEntryModel method;

    /**
     * Gives the target that is the whole project.
     *
     * @return the target
     */
    public static ScriptTarget everything()
    {
        return new ScriptTarget(null, null);
    }

    /**
     * Gives the target that is one class.
     *
     * @param type the class
     * @return the target
     */
    public static ScriptTarget of(ClassEntryModel type)
    {
        return new ScriptTarget(type, null);
    }

    /**
     * Gives the target that is one method.
     *
     * @param method the method
     * @return the target
     */
    public static ScriptTarget of(MethodEntryModel method)
    {
        return new ScriptTarget(method.getOwner(), method);
    }

    /**
     * Lists the classes to go through.
     *
     * @param project the project as it is now
     * @return the classes
     * @throws IllegalStateException if the target class is gone
     */
    List<ClassEntryModel> classesIn(ProjectModel project)
    {
        return type == null ? List.copyOf(project.getAllClasses()) : List.of(project.current(type));
    }

    /**
     * Gives the one method that is meant.
     *
     * @param project the project as it is now
     * @return the method, or null when all methods of the classes are meant
     * @throws IllegalStateException if the target method is gone
     */
    MethodEntryModel methodIn(ProjectModel project)
    {
        return method == null ? null : project.current(method);
    }

    /** @return whether one class or one of its methods is meant */
    boolean isOneClass()
    {
        return type != null;
    }

    @Override
    public String toString()
    {
        return method != null ? method.getOwner().getClassName() + "." + method.getName() + method.getDescriptor() : type != null ? type.getClassName() : "the whole project";
    }
}
