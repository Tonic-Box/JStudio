package com.tonic.service;

import com.tonic.model.FieldEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.model.Snapshot;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.MissingClassPolicy;
import com.tonic.yabr.renamer.Renamer;
import com.tonic.yabr.renamer.exception.RenameException;
import com.tonic.yabr.renamer.mapping.RenameMapping;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Renames classes, methods and fields together with every reference to them, each as one edit of the project. */
public final class ProjectRenames
{

    private ProjectRenames()
    {
    }

    /**
     * Renames a class.
     *
     * @param source the poster of the change event
     * @param project the project
     * @param oldName the class's internal name, with slashes
     * @param newName its new internal name
     * @param missing whether to rename when classes it may concern are missing
     * @throws MissingClassesException if that is all that stands against it and it is not to be renamed then
     * @throws RenameException if the name cannot be given to the class, in which case nothing changed
     */
    public static void renameClass(Object source, ProjectModel project, String oldName, String newName, MissingClassPolicy missing)
    {
        ProjectEdits.apply(source, project, "Rename class " + oldName.substring(oldName.lastIndexOf('/') + 1), Snapshot.Trigger.RENAME, edited ->
        {
            apply(new Renamer(edited.getClassPool()).mapClass(oldName, newName), missing);
            edited.renamed(new Renames(Map.of(oldName, newName), Map.of()));
            return null;
        });
    }

    /**
     * Renames a method together with the methods it overrides and those that override it.
     *
     * @param source the poster of the change event
     * @param project the project
     * @param method the method
     * @param newName its new name
     * @param missing whether to rename when classes it may concern are missing
     * @return how many methods were renamed
     * @throws MissingClassesException if that is all that stands against it and it is not to be renamed then
     * @throws RenameException if the name cannot be given to the methods, in which case nothing changed
     */
    public static int renameMethod(Object source, ProjectModel project, MethodEntryModel method, String newName, MissingClassPolicy missing)
    {
        String owner = method.getOwner().getClassName();
        String oldName = method.getName();
        String descriptor = method.getDescriptor();
        return ProjectEdits.apply(source, project, "Rename method " + oldName, Snapshot.Trigger.RENAME, edited ->
        {
            Renamer renamer = new Renamer(edited.getClassPool()).missingClasses(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS);
            Set<MethodEntry> related = renamer.findOverrides(owner, oldName, descriptor);
            Map<MemberName, String> renamed = new LinkedHashMap<>();
            related.forEach(one -> renamed.put(new MemberName(one.getOwnerName(), one.getName(), one.getDesc()), newName));

            apply(renamer.mapMethodInHierarchy(owner, oldName, descriptor, newName), missing);
            edited.renamed(new Renames(Map.of(), renamed));
            return renamed.size();
        });
    }

    /**
     * Renames a field.
     *
     * @param source the poster of the change event
     * @param project the project
     * @param field the field
     * @param newName its new name
     * @param missing whether to rename when classes it may concern are missing
     * @throws MissingClassesException if that is all that stands against it and it is not to be renamed then
     * @throws RenameException if the name cannot be given to the field, in which case nothing changed
     */
    public static void renameField(Object source, ProjectModel project, FieldEntryModel field, String newName, MissingClassPolicy missing)
    {
        MemberName renamed = new MemberName(field.getOwner().getClassName(), field.getName(), field.getDescriptor());
        ProjectEdits.apply(source, project, "Rename field " + renamed.getName(), Snapshot.Trigger.RENAME, edited ->
        {
            apply(new Renamer(edited.getClassPool()).mapField(renamed.getOwner(), renamed.getName(), renamed.getDescriptor(), newName), missing);
            edited.renamed(new Renames(Map.of(), Map.of(renamed, newName)));
            return null;
        });
    }

    /**
     * Applies renames to a class pool.
     *
     * @param renamer the renames
     * @param missing whether to rename when classes they may concern are missing
     * @throws MissingClassesException if that is all that stands against them and they are not to be applied then
     * @throws RenameException if they cannot be applied, in which case nothing changed
     */
    static void apply(Renamer renamer, MissingClassPolicy missing)
    {
        try
        {
            renamer.missingClasses(missing).apply();
        }
        catch (RenameException e)
        {
            Set<String> classNames = e.getResult().getMissingClasses();
            if (missing == MissingClassPolicy.FAIL && !classNames.isEmpty() && renamer.missingClasses(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS).validate().isValid())
            {
                throw new MissingClassesException(classNames);
            }
            throw e;
        }
    }

    /**
     * Applies those of many renames that can be applied, as part of an edit. Those that get in the way of others or name what cannot be renamed are left out.
     *
     * @param edited the project being edited
     * @param renamer the renames
     * @param missing whether to rename when classes they may concern are missing
     * @return what was renamed and what was not
     * @throws MissingClassesException if that is all that stands against them and they are not to be applied then
     */
    public static Outcome applyFitting(ProjectModel edited, Renamer renamer, MissingClassPolicy missing)
    {
        Map<RenameMapping, String> leftOut = renamer.missingClasses(missing).removeInvalid();
        apply(renamer, missing);

        Map<String, String> classes = new LinkedHashMap<>();
        renamer.getMappings().getClassMappings().forEach(mapping -> classes.put(mapping.getOldName(), mapping.getNewName()));
        Map<MemberName, String> members = new LinkedHashMap<>();
        renamer.getMappings().getMethodMappings().forEach(mapping -> members.put(new MemberName(mapping.getOwner(), mapping.getOldName(), mapping.getDescriptor()), mapping.getNewName()));
        renamer.getMappings().getFieldMappings().forEach(mapping -> members.put(new MemberName(mapping.getOwner(), mapping.getOldName(), mapping.getDescriptor()), mapping.getNewName()));
        Renames made = new Renames(classes, members);
        edited.renamed(made);
        return new Outcome(made, leftOut.size(), List.copyOf(new LinkedHashSet<>(leftOut.values())));
    }

    /** What many renames at once came to. */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Outcome
    {

        /** What was renamed. */
        private final Renames renames;

        /** How many names could not be given. */
        private final int leftOut;

        /** Why they could not. One reason may stand for several names. */
        private final List<String> reasons;
    }
}
