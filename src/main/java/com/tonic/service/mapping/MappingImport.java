package com.tonic.service.mapping;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.model.Snapshot;
import com.tonic.service.MissingClassesException;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectRenames;
import com.tonic.yabr.parser.MissingClassPolicy;
import com.tonic.yabr.renamer.Renamer;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.stream.Collectors;

/** Gives the classes, methods and fields of a project the names a mapping file has for them. */
public final class MappingImport
{

    private final Renamer renamer;
    private int absent;

    private MappingImport(Renamer renamer)
    {
        this.renamer = renamer;
    }

    /**
     * Renames as one edit of the project. A method is renamed together with those it overrides and those that override it. What the project does not have, what cannot be renamed and what would get in the way of something else is left out.
     *
     * @param source the poster of the change event
     * @param project the project
     * @param wanted the renames
     * @param missing whether to rename when classes the renames may concern are missing
     * @return what was renamed and what was not
     * @throws MissingClassesException if that is all that stands against the renames and they are not to be made then
     */
    public static Outcome apply(Object source, ProjectModel project, Renames wanted, MissingClassPolicy missing)
    {
        return ProjectEdits.apply(source, project, "Import mappings", Snapshot.Trigger.RENAME, edited -> new MappingImport(new Renamer(edited.getClassPool()).missingClasses(missing)).apply(edited, wanted, missing));
    }

    private Outcome apply(ProjectModel project, Renames wanted, MissingClassPolicy missing)
    {
        wanted.getClasses().forEach((className, newName) ->
        {
            if (project.isUserClass(className))
            {
                renamer.mapClass(className, newName);
            }
            else
            {
                absent++;
            }
        });
        wanted.getMembers().forEach((member, newName) -> map(project.getClass(member.getOwner()), member, newName));

        return new Outcome(ProjectRenames.applyFitting(project, renamer, missing), absent);
    }

    private void map(ClassEntryModel owner, MemberName member, String newName)
    {
        if (owner == null)
        {
            absent++;
        }
        else if (member.isMethod())
        {
            if (member.getName().startsWith("<") || owner.getMethod(member.getName(), member.getDescriptor()) == null)
            {
                absent++;
                return;
            }
            renamer.mapMethodInHierarchy(member.getOwner(), member.getName(), member.getDescriptor(), newName);
        }
        else
        {
            FieldEntryModel field = member.getDescriptor().isEmpty() ? onlyFieldNamed(owner, member.getName()) : owner.getField(member.getName(), member.getDescriptor());
            if (field == null)
            {
                absent++;
                return;
            }
            renamer.mapField(member.getOwner(), member.getName(), field.getDescriptor(), newName);
        }
    }

    private static FieldEntryModel onlyFieldNamed(ClassEntryModel owner, String name)
    {
        List<FieldEntryModel> named = owner.getFields().stream().filter(field -> field.getName().equals(name)).collect(Collectors.toList());
        return named.size() == 1 ? named.get(0) : null;
    }

    /** What an import of mappings came to. */
    @Getter
    @AllArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class Outcome
    {

        /** What was renamed and what could not be. */
        private final ProjectRenames.Outcome renames;

        /** How many entries of the file are about something the project does not have or that has no name of its own. */
        private final int absent;
    }
}
