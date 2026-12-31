package com.tonic.service.vm;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.live.LiveNames;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** The classes of a project for one program that runs in the VM. Like a JVM it loads a class when the program first needs it and keeps it as it was then, and all classes keep the names the program was started with. */
public final class ProgramClasses extends ClassPool
{
    private final LiveNames names;
    private final Set<String> loaded = ConcurrentHashMap.newKeySet();

    /**
     * Creates the classes of a program that starts now; none is loaded yet.
     *
     * @param names the names the program is started with
     */
    public ProgramClasses(LiveNames names)
    {
        this.names = names;
    }

    @Override
    public ClassFile get(String internalName)
    {
        if (internalName == null)
        {
            return null;
        }
        if (!loaded.contains(internalName))
        {
            load(internalName);
        }
        ClassFile own = super.get(internalName);
        if (own != null)
        {
            return own;
        }
        ClassFile inProject = names.getProject().getClassPool().get(internalName);
        return inProject != null && inProject.isLibrary() ? inProject : null;
    }

    private void load(String internalName)
    {
        ProjectModel project = names.getProject();
        project.getEditLock().lock();
        try
        {
            ClassEntryModel entry = loaded.contains(internalName) ? null : entryOf(project, internalName);
            if (entry != null)
            {
                loadClass(names.forJvm(List.of(entry.getClassFile())).get(0).write());
            }
            loaded.add(internalName);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException("The class " + internalName + " cannot be read", e);
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }

    private ClassEntryModel entryOf(ProjectModel project, String internalName)
    {
        String now = names.toProject().classAfter(internalName);
        return project.isUserClass(now) && names.toJvm().classAfter(now).equals(internalName) ? project.getClass(now) : null;
    }
}
