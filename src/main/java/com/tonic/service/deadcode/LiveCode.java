package com.tonic.service.deadcode;

import com.tonic.model.ProjectModel;
import com.tonic.yabr.analysis.CodeReferences;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.xref.Xref;
import com.tonic.yabr.analysis.xref.XrefDatabase;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.constpool.MemberRefItem;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The classes and members of a project that its entry points need: what can run, and what the JVM must find to link it. */
final class LiveCode
{

    private static final Set<String> CALLED_BY_THE_PLATFORM = Set.of("readObject", "writeObject", "readObjectNoData", "readResolve", "writeReplace");

    private final ClassPool pool;
    private final Set<String> userClasses;
    private final CallGraph callGraph;
    private final XrefDatabase references;

    private final Set<String> classes = new HashSet<>();
    private final Set<MethodReference> methods = new HashSet<>();
    private final Set<String> readFields = new HashSet<>();
    private final Map<String, Set<MethodReference>> writers = new HashMap<>();
    private final Deque<Runnable> pending = new ArrayDeque<>();

    LiveCode(ProjectModel project)
    {
        this.pool = project.getClassPool();
        this.userClasses = project.getUserClassNames();
        this.callGraph = project.callGraph();
        this.references = project.xrefDatabase();
    }

    void mark(String className)
    {
        if (userClasses.contains(className) && classes.add(className))
        {
            pending.add(() -> followClass(className));
        }
    }

    void mark(MethodEntry method)
    {
        mark(new MethodReference(method.getOwnerName(), method.getName(), method.getDesc()));
    }

    private void mark(MethodReference method)
    {
        if (userClasses.contains(method.getOwner()) && methods.add(method))
        {
            mark(method.getOwner());
            pending.add(() -> followMethod(method));
        }
    }

    /** Marks everything that what is marked so far needs. */
    void follow()
    {
        while (!pending.isEmpty())
        {
            pending.poll().run();
        }
    }

    boolean isLive(String className)
    {
        return classes.contains(className);
    }

    boolean isLive(MethodEntry method)
    {
        return methods.contains(new MethodReference(method.getOwnerName(), method.getName(), method.getDesc()));
    }

    boolean isRead(FieldEntry field)
    {
        return readFields.contains(key(field.getOwnerName(), field.getName(), field.getDesc()));
    }

    List<MethodReference> writersOf(FieldEntry field)
    {
        return new ArrayList<>(writers.getOrDefault(key(field.getOwnerName(), field.getName(), field.getDesc()), Collections.emptySet()));
    }

    private void followClass(String className)
    {
        ClassFile classFile = pool.get(className);
        for (Xref reference : references.getRefsFromClass(className))
        {
            if (reference.getSourceMethod() == null)
            {
                mark(reference.getTargetClass());
            }
        }
        for (MethodEntry method : classFile.getMethods())
        {
            boolean ofEnum = "java/lang/Enum".equals(classFile.getSuperClassName()) && (method.getName().equals("values") || method.getName().equals("valueOf"));
            if (ofEnum || CALLED_BY_THE_PLATFORM.contains(method.getName()))
            {
                mark(method);
            }
        }
    }

    private void followMethod(MethodReference method)
    {
        MethodEntry entry = pool.get(method.getOwner()).getMethod(method.getName(), method.getDescriptor());
        if (entry == null)
        {
            return;
        }
        callGraph.getNode(method).getCallees().forEach(this::mark);
        for (Xref reference : references.getRefsFromMethod(method))
        {
            follow(method, reference);
        }
        CodeReferences.accept(entry, new NamedClasses());
    }

    private void follow(MethodReference source, Xref reference)
    {
        String owner = reference.getTargetClass();
        switch (reference.getType())
        {
            case METHOD_OVERRIDE:
                break;
            case FIELD_WRITE:
                writers.computeIfAbsent(key(owner, reference.getTargetMember(), reference.getTargetDescriptor()), field -> new LinkedHashSet<>()).add(source);
                break;
            case FIELD_READ:
            case BOOTSTRAP_ARG_FIELD:
                readFields.add(key(owner, reference.getTargetMember(), reference.getTargetDescriptor()));
                break;
            case METHOD_CALL:
            case BOOTSTRAP_METHOD:
            case BOOTSTRAP_ARG_METHOD:
                mark(new MethodReference(owner, reference.getTargetMember(), reference.getTargetDescriptor()));
                break;
            default:
                mark(owner);
        }
    }

    private static String key(String owner, String name, String descriptor)
    {
        return owner + '.' + name + ' ' + descriptor;
    }

    /** Marks the classes code names to reach a member, which the JVM loads even where another class declares it. */
    private final class NamedClasses implements CodeReferences.Visitor
    {

        @Override
        public void call(Instruction at, String owner, String name, String descriptor)
        {
            mark(owner);
        }

        @Override
        public void field(Instruction at, String owner, String name, String descriptor)
        {
            mark(owner);
        }

        @Override
        public void handle(Instruction at, MemberRefItem<?> member, int referenceKind)
        {
            mark(member.getOwner());
        }
    }
}
