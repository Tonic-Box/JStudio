package com.tonic.service.live;

import com.tonic.event.EventBus;
import com.tonic.event.events.LiveCodeReplacedEvent;
import com.tonic.live.LiveSession;
import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.LoadedClass;
import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.service.ConsoleLogService;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectService;
import com.tonic.service.live.trace.MethodTracer;
import com.tonic.util.Failures;
import com.tonic.yabr.parser.ClassFile;
import lombok.Getter;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A project and the JVM that runs its classes. */
@Getter
public final class LiveProject
{

    private final LiveSession session;
    private final LiveNames names;
    private final MethodTracer tracer;

    /**
     * Joins a JVM to a project.
     *
     * @param session the connection to the JVM
     * @param names the names of the project's classes in the JVM
     */
    public LiveProject(LiveSession session, LiveNames names)
    {
        this.session = session;
        this.names = names;
        this.tracer = new MethodTracer(session);
    }

    /**
     * Reads the classes loaded in a JVM into a project that is not the current one, logging those the JVM does not give.
     *
     * @param session the connection to the JVM
     * @param withPlatform whether to read the classes of Java itself too
     * @param progress told how many classes were read
     * @return the project
     * @throws IOException if the connection to the JVM fails
     */
    public static LiveProject read(LiveSession session, boolean withPlatform, ProjectService.ProgressCallback progress) throws IOException
    {
        ProjectModel project = ProjectService.getInstance().newProject("live:" + session.getPid());
        List<LoadedClass> loaded = session.listClasses().stream().filter(each -> withPlatform || !each.isPlatform()).collect(Collectors.toList());
        loaded.forEach(LiveProject::logDuplicate);
        fetch(session, namesOf(loaded.stream()), progress).forEach(project::addClass);
        project.takeChanges();
        return new LiveProject(session, new LiveNames(project));
    }

    private static void logDuplicate(LoadedClass loaded)
    {
        if (loaded.getLoaderCount() > 1)
        {
            ConsoleLogService.getInstance().warn(loaded.getInternalName().replace('/', '.') + " is loaded by " + loaded.getLoaderCount() + " class loaders; JStudio shows and changes one of them");
        }
    }

    private static List<String> namesOf(Stream<LoadedClass> classes)
    {
        return classes.map(LoadedClass::getInternalName).collect(Collectors.toList());
    }

    private static List<ClassFile> fetch(LiveSession session, List<String> names, ProjectService.ProgressCallback progress) throws IOException
    {
        List<ClassFile> fetched = new ArrayList<>();
        AtomicInteger done = new AtomicInteger();
        session.fetchClasses(names, part ->
        {
            for (ClassBytes loaded : part)
            {
                parse(loaded).ifPresent(fetched::add);
            }
            progress.onProgress(done.addAndGet(part.size()), names.size(), "Reading classes");
        });
        return fetched;
    }

    private static Optional<ClassFile> parse(ClassBytes loaded)
    {
        try
        {
            if (loaded.getError() == null)
            {
                return Optional.of(new ClassFile(new ByteArrayInputStream(loaded.getBytes())));
            }
            ConsoleLogService.getInstance().error(loaded.getInternalName() + " cannot be read: " + loaded.getError());
        }
        catch (IOException | RuntimeException e)
        {
            ConsoleLogService.getInstance().error(loaded.getInternalName() + " cannot be read", e);
        }
        return Optional.empty();
    }

    /** @return the project */
    public ProjectModel getProject()
    {
        return names.getProject();
    }

    /**
     * Adds the classes that the JVM has loaded and the project does not have, apart from those of Java itself.
     *
     * @param progress told how many classes were read
     * @return how many classes were added
     * @throws IOException if the connection to the JVM fails
     */
    public int addLoaded(ProjectService.ProgressCallback progress) throws IOException
    {
        Renames toProject = names.toProject();
        List<String> unknown = namesOf(session.listClasses().stream().filter(loaded -> !loaded.isPlatform() && !isKnown(loaded.getInternalName(), toProject)));
        List<ClassFile> added = add(fetch(session, unknown, progress));
        return added.size();
    }

    /**
     * Adds a class to the project as the JVM loads it.
     *
     * @param classBytes the class file
     * @return the class's internal name, or empty when the project has it already or it cannot be read
     * @throws IOException if the connection to the JVM fails
     */
    public Optional<String> addCaptured(byte[] classBytes) throws IOException
    {
        Optional<ClassFile> loaded = parse(ClassBytes.of("A class that was just loaded", classBytes));
        if (loaded.isEmpty() || isKnown(loaded.get().getClassName(), names.toProject()))
        {
            return Optional.empty();
        }
        return Optional.of(add(List.of(loaded.get())).get(0).getClassName());
    }

    private boolean isKnown(String nameInJvm, Renames toProject)
    {
        return getProject().getClass(toProject.classAfter(nameInJvm)) != null;
    }

    private List<ClassFile> add(List<ClassFile> arrivals) throws IOException
    {
        List<ClassFile> named = names.forProject(arrivals, this::findLoaded);
        ProjectEdits.addArrivals(this, getProject(), named);
        return named;
    }

    private Collection<ClassFile> findLoaded(Set<String> candidates) throws IOException
    {
        Renames toProject = names.toProject();
        return fetch(session, candidates.stream().filter(name -> isKnown(name, toProject)).collect(Collectors.toList()), ProjectService.ProgressCallback.NONE);
    }

    /**
     * Makes classes run as they are in the project now. Only method bodies can differ from what runs.
     *
     * @param edited the classes, under the names the project uses
     * @param changedMethods the name and descriptor of each method to change, by the internal name of its class; a class that is left out is replaced as a whole
     * @return the classes as they run now, under the names the project uses
     * @throws IllegalStateException if a method or field was added, removed or is not in the class that runs
     * @throws IOException if the JVM refuses a class or the connection to it fails
     */
    public List<ClassFile> redefine(List<ClassFile> edited, Map<String, Set<String>> changedMethods) throws IOException
    {
        try
        {
            return replace(edited, changedMethods);
        }
        finally
        {
            EventBus.getInstance().post(new LiveCodeReplacedEvent(this));
        }
    }

    private List<ClassFile> replace(List<ClassFile> edited, Map<String, Set<String>> changedMethods) throws IOException
    {
        Renames toJvm = names.toJvm();
        List<ClassFile> forJvm = names.forJvm(edited);
        List<byte[]> replacements = new ArrayList<>();
        List<ClassFile> result = new ArrayList<>();
        for (int i = 0; i < edited.size(); i++)
        {
            ClassFile inProject = edited.get(i);
            ClassFile inJvm = forJvm.get(i);
            byte[] running = session.fetchClassBytes(inJvm.getClassName());
            Set<String> changed = changedMethods.get(inProject.getClassName());
            if (changed == null)
            {
                replacements.add(LivePatch.validateAgainst(running, inJvm));
                result.add(inProject);
            }
            else
            {
                Set<String> changedInJvm = changed.stream().map(key -> keyAfter(inProject.getClassName(), key, toJvm)).collect(Collectors.toSet());
                replacements.add(LivePatch.graftOnto(running, inJvm, changedInJvm));
                result.add(graftedInProject(inProject, changed));
            }
        }
        for (int i = 0; i < edited.size(); i++)
        {
            session.redefineClass(forJvm.get(i).getClassName(), replacements.get(i));
        }
        traceAgain(forJvm.stream().map(ClassFile::getClassName).collect(Collectors.toList()));
        return result;
    }

    private void traceAgain(List<String> classNames)
    {
        try
        {
            tracer.resume(classNames).forEach((method, reason) -> ConsoleLogService.getInstance().warn(names.toProject().memberAfter(method) + " is no longer traced: " + reason));
        }
        catch (IOException e)
        {
            ConsoleLogService.getInstance().warn("Methods of the patched classes are no longer traced: " + Failures.describe(e));
        }
    }

    private static String keyAfter(String owner, String key, Renames renames)
    {
        int descriptor = key.indexOf('(');
        MemberName later = renames.memberAfter(new MemberName(owner, key.substring(0, descriptor), key.substring(descriptor)));
        return later.getName() + later.getDescriptor();
    }

    private ClassFile graftedInProject(ClassFile edited, Set<String> changed) throws IOException
    {
        ClassFile current = getProject().getClass(edited.getClassName()).getClassFile();
        return new ClassFile(new ByteArrayInputStream(LivePatch.graftOnto(current.write(), edited, changed)));
    }
}
