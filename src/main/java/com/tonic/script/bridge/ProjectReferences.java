package com.tonic.script.bridge;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.callgraph.CallGraph;
import com.tonic.yabr.analysis.callgraph.CallGraphNode;
import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Finds the classes and methods that scripts name, either as text such as com/example/Service.process(I)V or by an object another helper gave them. */
@RequiredArgsConstructor
final class ProjectReferences
{

    private final ProjectModel project;

    /** The name of a method or field, of which the owner and the descriptor may be left out. */
    @Getter
    @RequiredArgsConstructor
    static final class Member
    {

        private final String owner;
        private final String name;
        private final String descriptor;

        private boolean matches(String otherName, String otherDescriptor)
        {
            return name.equals(otherName) && (descriptor == null || descriptor.equals(otherDescriptor));
        }

        @Override
        public String toString()
        {
            return (owner == null ? "" : owner + ".") + name + (descriptor == null ? "" : descriptor);
        }
    }

    /**
     * Gives the internal name of a class.
     *
     * @param value a name, or an object that stands for a class or one of its members
     * @return the name of the project's class where there is one, else the given name with slashes
     */
    String classNameOf(ScriptValue value)
    {
        ClassEntryModel type = value.asJava(ClassEntryModel.class);
        if (type != null)
        {
            return type.getClassName();
        }
        String name = value.isObject() ? textOf(value.asObject(), "className", "owner", "name") : value.asString();
        if (name == null)
        {
            throw new ScriptException("Expected a class, but got " + value.describe());
        }
        ClassEntryModel found = project.findClassByName(name);
        return found != null ? found.getClassName() : name.replace('.', '/');
    }

    /**
     * Reads the name of a method or field.
     *
     * @param value text, or an object with members such as className, name and desc
     * @return the name, with the owner as the project knows it
     */
    Member memberOf(ScriptValue value)
    {
        MethodEntryModel method = value.asJava(MethodEntryModel.class);
        if (method != null)
        {
            return new Member(method.getOwner().getClassName(), method.getName(), method.getDescriptor());
        }
        FieldEntryModel field = value.asJava(FieldEntryModel.class);
        if (field != null)
        {
            return new Member(field.getOwner().getClassName(), field.getName(), field.getDescriptor());
        }

        Member member = value.isObject() ? read(value.asObject()) : read(value.asString());
        if (member.name == null || member.owner == null)
        {
            throw new ScriptException("Expected a method such as com/example/Service.process, but got " + value.describe());
        }
        return new Member(classNameOf(ScriptValue.string(member.owner)), member.name, member.descriptor);
    }

    private static Member read(ScriptObject object)
    {
        return new Member(textOf(object, "className", "owner"), textOf(object, "name", "methodName"), textOf(object, "desc", "descriptor", "methodDesc", "methodDescriptor"));
    }

    private static String textOf(ScriptObject object, String... names)
    {
        return Stream.of(names).map(object::get).filter(ScriptValue::isString).map(ScriptValue::asString).findFirst().orElse(null);
    }

    private static Member read(String text)
    {
        int parameters = text.indexOf('(');
        String path = parameters < 0 ? text : text.substring(0, parameters);
        int dot = path.lastIndexOf('.');
        return new Member(dot < 0 ? null : path.substring(0, dot), path.substring(dot + 1), parameters < 0 ? null : text.substring(parameters));
    }

    /**
     * Finds the methods of the project that a name fits.
     *
     * @param member the name
     * @return the methods, all overloads when the descriptor is left out; empty when the class is not in the project
     * @throws ScriptException if the class is in the project and has no such method
     */
    List<MethodEntryModel> methods(Member member)
    {
        ClassEntryModel owner = project.getClass(member.owner);
        if (owner == null)
        {
            return List.of();
        }
        List<MethodEntryModel> found = owner.getMethods().stream().filter(method -> member.matches(method.getName(), method.getDescriptor())).collect(Collectors.toList());
        if (found.isEmpty())
        {
            throw new ScriptException("There is no method " + member);
        }
        return found;
    }

    /**
     * Finds a method and lifts its code.
     *
     * @param value the method; the first overload with code is taken when the descriptor is left out
     * @return the lifted method
     * @throws ScriptException if the project has no such method or it has no code
     */
    IRMethod lift(ScriptValue value)
    {
        Member member = memberOf(value);
        MethodEntryModel method = methods(member).stream().filter(MethodEntryModel::hasCode).findFirst().orElseThrow(() -> new ScriptException("The project has no code for " + member));
        return new SSA(method.getOwner().getClassFile().getConstPool()).lift(method.getMethodEntry());
    }

    /**
     * Finds the methods a name fits in a call graph, those of libraries included.
     *
     * @param value the method; every overload is meant when the descriptor is left out
     * @param graph the graph
     * @return the methods; empty when neither the project nor its calls know one
     * @throws ScriptException if the class is in the project and has no such method
     */
    List<MethodReference> references(ScriptValue value, CallGraph graph)
    {
        Member member = memberOf(value);
        List<MethodEntryModel> declared = methods(member);
        if (!declared.isEmpty())
        {
            return declared.stream().map(method -> new MethodReference(member.owner, method.getName(), method.getDescriptor())).collect(Collectors.toList());
        }
        return graph.getAllNodes().stream().map(CallGraphNode::getReference).filter(reference -> reference.getOwner().equals(member.owner) && member.matches(reference.getName(), reference.getDescriptor())).collect(Collectors.toList());
    }
}
