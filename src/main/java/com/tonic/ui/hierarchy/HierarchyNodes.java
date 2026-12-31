package com.tonic.ui.hierarchy;

import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Symbol;
import com.tonic.service.TypeRelations;
import com.tonic.ui.core.util.JvmDescriptorFormatter;
import com.tonic.util.AccessFlags;
import com.tonic.util.VisibleText;
import com.tonic.yabr.parser.ClassFile;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Makes the nodes of hierarchies. */
final class HierarchyNodes
{

    private static final String OBJECT = "java/lang/Object";

    private final ProjectModel project;
    private final TypeRelations relations;

    /**
     * Reads what the classes of a project extend and implement, which does not belong on the event thread.
     *
     * @param project the project
     */
    HierarchyNodes(ProjectModel project)
    {
        this.project = project;
        this.relations = new TypeRelations(project);
    }

    /**
     * Makes the nodes of a class: what it extends and implements, and what extends and implements it, all the way up and down.
     *
     * @param className the internal name of the class
     * @return the root, which is no class itself
     */
    HierarchyNode aroundType(String className)
    {
        HierarchyNode above = new HierarchyNode("Supertypes (" + relations.getAllSupertypes(className).size() + ")", related(className, List.of(className), TypeRelations::getSupertypes));
        HierarchyNode below = new HierarchyNode("Subtypes (" + relations.getAllSubtypes(className).size() + ")", related(className, List.of(className), TypeRelations::getSubtypes));
        return new HierarchyNode(className, List.of(above, below));
    }

    private List<HierarchyNode> related(String className, List<String> above, BiFunction<TypeRelations, String, List<String>> next)
    {
        return next.apply(relations, className).stream().filter(name -> !above.contains(name)).map(name ->
        {
            List<String> path = new ArrayList<>(above);
            path.add(name);
            return type(name, () -> related(name, path, next));
        }).collect(Collectors.toList());
    }

    /**
     * Lists what the project has that overrides or implements a method, or extends or implements a class.
     *
     * @param symbol the class or method
     * @return the root, which is none of them itself
     */
    HierarchyNode implementing(Symbol symbol)
    {
        return symbol.isMethod() ? methods(relations.getOverriding(symbol.getMember())) : types(relations.getAllSubtypes(symbol.getClassName()).stream().filter(project::isUserClass));
    }

    /**
     * Lists what a method overrides or implements, or what a class itself extends or implements.
     *
     * @param symbol the class or method
     * @return the root, which is none of them itself
     */
    HierarchyNode above(Symbol symbol)
    {
        return symbol.isMethod() ? methods(relations.getOverridden(symbol.getMember())) : types(relations.getSupertypes(symbol.getClassName()).stream().filter(name -> !name.equals(OBJECT)));
    }

    private HierarchyNode types(Stream<String> classNames)
    {
        return new HierarchyNode("", classNames.map(name -> type(name, List::of)).collect(Collectors.toList()));
    }

    private HierarchyNode methods(List<MemberName> methods)
    {
        return new HierarchyNode("", methods.stream().map(method -> method(Symbol.of(method))).collect(Collectors.toList()));
    }

    private HierarchyNode type(String className, Supplier<List<HierarchyNode>> below)
    {
        ClassFile classFile = project.getClassPool().get(className);
        boolean isInterface = classFile != null && AccessFlags.isInterface(classFile.getAccess());
        return new HierarchyNode(nameOf(Symbol.of(className)) + packageOf(className), Symbol.of(className), isInterface ? "interface" : "class", project.isUserClass(className), below);
    }

    private HierarchyNode method(Symbol symbol)
    {
        return new HierarchyNode(nameOf(symbol) + packageOf(symbol.getClassName()), symbol, "method_public", project.isUserClass(symbol.getClassName()), List::of);
    }

    private static String packageOf(String className)
    {
        int end = className.lastIndexOf('/');
        return end < 0 ? "" : VisibleText.of(" (" + className.substring(0, end).replace('/', '.') + ")");
    }

    /**
     * Names a class or member as briefly as it can be told from others of its package.
     *
     * @param symbol the class or member
     * @return its name without the package
     */
    static String nameOf(Symbol symbol)
    {
        String className = JvmDescriptorFormatter.getSimpleClassName(symbol.getClassName());
        MemberName member = symbol.getMember();
        if (member == null)
        {
            return VisibleText.of(className);
        }
        return VisibleText.of(className + "." + member.getName() + (member.isMethod() ? JvmDescriptorFormatter.formatDescriptorParams(member.getDescriptor()) : ""));
    }
}
