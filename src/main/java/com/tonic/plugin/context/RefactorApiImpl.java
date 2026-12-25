package com.tonic.plugin.context;

import com.tonic.event.EventBus;
import com.tonic.event.events.ProjectRenamedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.RefactorApi;
import com.tonic.yabr.renamer.Renamer;
import com.tonic.yabr.renamer.exception.RenameException;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The RefactorApi over YABR's Renamer, working on the project its plugin context supplies and invalidating the renamed class's decompile cache. */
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
            new Renamer(project.getClassPool()).mapClass(oldInternal, newInternal).apply();
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        project.notifyClassRenamed(oldInternal, newInternal);
        ClassEntryModel renamed = project.getClass(newInternal);
        if (renamed != null)
        {
            renamed.invalidateDecompilationCache();
        }
        EventBus.getInstance().post(new ProjectRenamedEvent(this, ProjectRenamedEvent.Kind.CLASS, oldInternal, newInternal, null));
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
        try
        {
            new Renamer(project.getClassPool()).mapMethod(internal, name, desc, newName).apply();
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        cls.invalidateDecompilationCache();
        EventBus.getInstance().post(new ProjectRenamedEvent(this, ProjectRenamedEvent.Kind.METHOD, internal, internal, name));
        return ok("Renamed method " + name + desc + " -> " + newName + " in " + dotted(internal) + " (all call sites updated).");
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
            new Renamer(project.getClassPool()).mapField(internal, name, desc, newName).apply();
        }
        catch (RenameException e)
        {
            return fail("Rename failed: " + e.getMessage());
        }
        cls.invalidateDecompilationCache();
        EventBus.getInstance().post(new ProjectRenamedEvent(this, ProjectRenamedEvent.Kind.FIELD, internal, internal, name));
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
