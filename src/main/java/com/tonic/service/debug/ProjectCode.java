package com.tonic.service.debug;

import com.tonic.model.ClassPools;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.service.live.LiveAttachService;
import com.tonic.service.live.LiveNames;
import com.tonic.service.live.LiveProject;
import com.tonic.service.live.RunningCode;
import com.tonic.service.live.trace.TracedCode;
import com.tonic.live.value.TypeNames;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MethodEntry;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The code of the project as it helps to read a running program, which keeps the names and the code it was started with. */
public final class ProjectCode
{
    private final LiveNames names;
    private final Map<MethodEntry, LocalSlots> slots = new HashMap<>();
    private final Map<ClassFile, ClassFile> copies = new HashMap<>();
    /** The methods that were found so far, by what the program runs. They are still needed when the project has replaced them. */
    private final Map<Map.Entry<MemberName, ByteBuffer>, MethodEntry> found = new HashMap<>();
    private long version;

    /**
     * Follows a program that starts now.
     *
     * @param names the names the program is started with
     */
    public ProjectCode(LiveNames names)
    {
        this.names = names;
    }

    /**
     * Tells the classes of the project from those of libraries.
     *
     * @param className an internal name in the program
     * @return true if the project has the class
     */
    public boolean isOwn(String className)
    {
        return names.getProject().isUserClass(names.toProject().classAfter(className));
    }

    /**
     * Follows a member to the project.
     *
     * @param member the member in the program
     * @return what the project calls it
     */
    public MemberName inProject(MemberName member)
    {
        return names.toProject().memberAfter(member);
    }

    /**
     * Follows a type to the project.
     *
     * @param descriptor the descriptor in the program
     * @return the descriptor in the project
     */
    public String typeInProject(String descriptor)
    {
        int element = descriptor.lastIndexOf('[') + 1;
        if (!descriptor.startsWith("L", element))
        {
            return descriptor;
        }
        String className = descriptor.substring(element + 1, descriptor.length() - 1);
        return descriptor.substring(0, element + 1) + names.toProject().classAfter(className) + ";";
    }

    /**
     * Writes the readable name of a type of the program.
     *
     * @param descriptor the descriptor in the program
     * @return the name the project uses, without the package
     */
    public String typeName(String descriptor)
    {
        return TypeNames.simple(typeInProject(descriptor));
    }

    /**
     * Lists the variables that hold a value at an instruction.
     *
     * @param place the instruction in the program
     * @param code the bytecode of the method in the program
     * @param own the method itself where the program has it to look at, or null
     * @return the variables, or null when the code of the method is not known
     */
    public List<LocalSlot> slotsAt(CodePlace place, byte[] code, MethodEntry own)
    {
        forgetOldCode();
        MethodEntry inProject = methodOf(place, code);
        MethodEntry known = inProject != null ? inProject : own;
        if (known == null || known.getCodeAttribute() == null)
        {
            return null;
        }
        return slots.computeIfAbsent(known, this::slotsOf).at(place.getOffset());
    }

    /**
     * Finds the method of the project or its libraries that the program runs.
     *
     * @param place the instruction in the program
     * @param code the bytecode of the method in the program
     * @return the method, which the project may have replaced by now, or null when it is not known
     */
    MethodEntry methodOf(CodePlace place, byte[] code)
    {
        Map.Entry<MemberName, ByteBuffer> running = Map.entry(place.getMethod(), ByteBuffer.wrap(code));
        MethodEntry method = find(names.getProject(), inProject(place.getMethod()));
        if (method != null && RunningCode.is(method, code))
        {
            found.put(running, method);
            return method;
        }
        MethodEntry earlier = found.get(running);
        return earlier != null && RunningCode.is(earlier, code) ? earlier : null;
    }

    /**
     * Compares the code a program runs with that of the project.
     *
     * @param project the project
     * @param method the method under the name the project uses
     * @param code its bytecode in the program
     * @return true if the project has the method with the same instructions
     */
    static boolean isCurrent(ProjectModel project, MemberName method, byte[] code)
    {
        MethodEntry inProject = find(project, method);
        return inProject != null && RunningCode.is(inProject, code);
    }

    /**
     * Finds an instruction of the project in the code a program runs.
     *
     * @param place the instruction, under the names of the program
     * @param code the bytecode of the method in the program
     * @return where it is, or -1 if the program runs other code than the project has
     */
    int offsetIn(CodePlace place, byte[] code)
    {
        MemberName inProject = inProject(place.getMethod());
        if (isCurrent(names.getProject(), inProject, code))
        {
            return place.getOffset();
        }
        TracedCode traced = tracedCode(place.getMethod(), code);
        return traced != null && isCurrent(names.getProject(), inProject, traced.getOwnCode()) ? traced.toTraced(place.getOffset()) : -1;
    }

    /**
     * Finds the code a method of the attached program runs with while its calls are traced.
     *
     * @param method the method in the program
     * @param code its bytecode there
     * @return the code, or null if this is not the code of a traced method
     */
    static TracedCode tracedCode(MemberName method, byte[] code)
    {
        LiveProject live = LiveAttachService.getInstance().getLive();
        return live == null ? null : live.getTracer().find(method, code);
    }

    private void forgetOldCode()
    {
        long now = names.getProject().getBytecodeVersion();
        if (now != version)
        {
            slots.clear();
            copies.clear();
            version = now;
        }
    }

    private static MethodEntry find(ProjectModel project, MemberName method)
    {
        ClassPool pool = project.getClassPool();
        ClassFile owner = pool == null ? null : pool.get(method.getOwner());
        return owner == null ? null : owner.getMethods().stream().filter(candidate -> candidate.getName().equals(method.getName()) && candidate.getDesc().equals(method.getDescriptor())).findFirst().orElse(null);
    }

    private LocalSlots slotsOf(MethodEntry method)
    {
        return new LocalSlots(copies.computeIfAbsent(method.getClassFile(), this::copyOf), method);
    }

    private ClassFile copyOf(ClassFile classFile)
    {
        ProjectModel project = names.getProject();
        project.getEditLock().lock();
        try
        {
            return ClassPools.withCopyOf(classFile).getClasses().get(0);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("The class " + classFile.getClassName() + " cannot be read: " + e.getMessage(), e);
        }
        finally
        {
            project.getEditLock().unlock();
        }
    }
}
