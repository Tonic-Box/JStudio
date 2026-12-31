package com.tonic.plugin.context;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.RefactorApi;
import com.tonic.service.ProjectRenames;
import com.tonic.yabr.parser.MissingClassPolicy;
import com.tonic.yabr.renamer.exception.RenameException;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The RefactorApi over YABR's Renamer, working on the project its plugin context supplies. */
public class RefactorApiImpl implements RefactorApi
{

    private final Supplier<ProjectModel> project;

    /**
     * Creates the API over the project a context supplies.
     *
     * @param project supplies the project to rename in, or null when none is open
     */
    public RefactorApiImpl(Supplier<ProjectModel> project)
    {
        this.project = project;
    }

    @Override
    public RenameResult renameClass(String oldName, String newName)
    {
        ProjectModel project = this.project.get();
        if (project == null || project.getClassPool() == null)
        {
            return fail("No project is loaded.");
        }
        if (isBlank(oldName) || isBlank(newName))
        {
            return fail("Provide the class name and the new class name.");
        }
        String oldInternal = normalize(oldName);
        String newInternal = normalize(newName);
        if (oldInternal.equals(newInternal))
        {
            return fail("The new name is the same as the old name.");
        }
        if (project.getClass(oldInternal) == null)
        {
            return fail("Class not found: " + oldName + " (use the internal or dotted class name).");
        }
        if (project.getClass(newInternal) != null)
        {
            return fail("A class named " + dotted(newInternal) + " already exists.");
        }
        try
        {
            ProjectRenames.renameClass(this, project, oldInternal, newInternal, MissingClassPolicy.FAIL);
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        return ok("Renamed class " + dotted(oldInternal) + " -> " + dotted(newInternal) + " (all references updated).");
    }

    @Override
    public RenameResult renameMethod(String className, String name, String descriptor, String newName)
    {
        ProjectModel project = this.project.get();
        if (project == null || project.getClassPool() == null)
        {
            return fail("No project is loaded.");
        }
        if (isBlank(className) || isBlank(name) || isBlank(newName))
        {
            return fail("Provide the class, the method name and the new name.");
        }
        if (name.equals(newName))
        {
            return fail("The new name is the same as the old name.");
        }
        String internal = normalize(className);
        ClassEntryModel cls = project.getClass(internal);
        if (cls == null)
        {
            return fail("Class not found: " + className + " (use the internal or dotted class name).");
        }
        List<String> descs = new ArrayList<>();
        for (MethodEntryModel m : cls.getMethods())
        {
            if (name.equals(m.getName()))
            {
                descs.add(m.getMethodEntry().getDesc());
            }
        }
        if (descs.isEmpty())
        {
            return fail("Method not found: " + name + " in " + dotted(internal) + ".");
        }
        String desc = descriptor;
        if (isBlank(desc))
        {
            if (descs.size() > 1)
            {
                return fail("Method '" + name + "' is overloaded in " + dotted(internal) + "; pass a descriptor. Candidates: " + String.join(", ", descs));
            }
            desc = descs.get(0);
        }
        else if (!descs.contains(desc))
        {
            return fail("No method " + name + desc + " in " + dotted(internal) + ".");
        }
        int renamed;
        try
        {
            renamed = ProjectRenames.renameMethod(this, project, cls.getMethod(name, desc), newName, MissingClassPolicy.FAIL);
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        return ok("Renamed method " + name + desc + " -> " + newName + " in " + dotted(internal) + (renamed > 1 ? " and " + (renamed - 1) + " methods it overrides or is overridden by" : "") + " (all call sites updated).");
    }

    @Override
    public RenameResult renameField(String className, String name, String descriptor, String newName)
    {
        ProjectModel project = this.project.get();
        if (project == null || project.getClassPool() == null)
        {
            return fail("No project is loaded.");
        }
        if (isBlank(className) || isBlank(name) || isBlank(newName))
        {
            return fail("Provide the class, the field name and the new name.");
        }
        if (name.equals(newName))
        {
            return fail("The new name is the same as the old name.");
        }
        String internal = normalize(className);
        ClassEntryModel cls = project.getClass(internal);
        if (cls == null)
        {
            return fail("Class not found: " + className + " (use the internal or dotted class name).");
        }
        List<String> descs = new ArrayList<>();
        for (FieldEntryModel f : cls.getFields())
        {
            if (name.equals(f.getName()))
            {
                descs.add(f.getFieldEntry().getDesc());
            }
        }
        if (descs.isEmpty())
        {
            return fail("Field not found: " + name + " in " + dotted(internal) + ".");
        }
        String desc = descriptor;
        if (isBlank(desc))
        {
            desc = descs.get(0);
        }
        else if (!descs.contains(desc))
        {
            return fail("No field " + name + " " + desc + " in " + dotted(internal) + ".");
        }
        try
        {
            ProjectRenames.renameField(this, project, cls.getField(name, desc), newName, MissingClassPolicy.FAIL);
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        return ok("Renamed field " + name + " -> " + newName + " in " + dotted(internal) + " (all accesses updated).");
    }

    private static RenameResult ok(String message)
    {
        return new RenameResult(true, message);
    }

    private static RenameResult fail(String message)
    {
        return new RenameResult(false, message);
    }

    private static boolean isBlank(String s)
    {
        return s == null || s.isBlank();
    }

    private static String normalize(String name)
    {
        return name == null ? null : name.trim().replace('.', '/');
    }

    private static String dotted(String internal)
    {
        return internal == null ? null : internal.replace('/', '.');
    }
}
