package com.tonic.cli.output;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.util.DescriptorParser;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.stream.Collectors;

/** What the command line tells about a project and its classes, as text or as JSON. */
public final class ProjectInfo
{

    private static final String INDENT = "  ";

    private final ProjectModel project;

    /**
     * Creates the information about a project.
     *
     * @param project the project
     */
    public ProjectInfo(ProjectModel project)
    {
        this.project = project;
    }

    /**
     * Counts the project's packages, classes, methods and fields.
     *
     * @param asJson true for JSON, false for text
     * @return the counts
     */
    public String statistics(boolean asJson)
    {
        int methods = project.getAllClasses().stream().mapToInt(entry -> entry.getMethods().size()).sum();
        int fields = project.getAllClasses().stream().mapToInt(entry -> entry.getFields().size()).sum();
        if (!asJson)
        {
            return "Packages: " + project.getPackages().size() + "\nClasses: " + project.getClassCount() + "\nMethods: " + methods + "\nFields: " + fields + "\n";
        }
        JsonObject json = new JsonObject();
        json.addProperty("packages", project.getPackages().size());
        json.addProperty("classes", project.getClassCount());
        json.addProperty("methods", methods);
        json.addProperty("fields", fields);
        return JsonText.of(json);
    }

    /**
     * Lists the project's packages with their class counts.
     *
     * @param asJson true for JSON, false for text
     * @return the overview
     */
    public String overview(boolean asJson)
    {
        JsonArray packages = new JsonArray();
        StringBuilder text = new StringBuilder("Target: " + project.getProjectName() + "\nClasses: " + project.getClassCount() + "\n\nPackages:\n");
        for (String name : project.getPackages())
        {
            int classes = project.getClassesInPackage(name).size();
            text.append(INDENT).append(name.isEmpty() ? "(default)" : name.replace('/', '.')).append(" (").append(classes).append(" classes)\n");
            JsonObject json = new JsonObject();
            json.addProperty("name", name.replace('/', '.'));
            json.addProperty("classes", classes);
            packages.add(json);
        }
        if (!asJson)
        {
            return text.toString();
        }
        JsonObject json = new JsonObject();
        json.addProperty("target", project.getProjectName());
        json.addProperty("classes", project.getClassCount());
        json.add("packages", packages);
        return JsonText.of(json);
    }

    /**
     * Lists the names of the project's classes.
     *
     * @param part what the dotted name has to contain, or empty for all classes
     * @return the names, one per line
     */
    public String classNames(String part)
    {
        return project.getAllClasses().stream().map(entry -> entry.getClassName().replace('/', '.')).filter(name -> name.contains(part)).map(name -> INDENT + name + "\n").collect(Collectors.joining());
    }

    /**
     * Describes a class with its members.
     *
     * @param entry the class
     * @param withFields whether to list the fields
     * @param withMethods whether to list the methods
     * @param asJson true for JSON, false for text
     * @return the description
     */
    public String describe(ClassEntryModel entry, boolean withFields, boolean withMethods, boolean asJson)
    {
        return asJson ? JsonText.of(classJson(entry, withFields, withMethods)) : classText(entry, withFields, withMethods);
    }

    private static String classText(ClassEntryModel entry, boolean withFields, boolean withMethods)
    {
        StringBuilder text = new StringBuilder("Class: " + entry.getClassName().replace('/', '.') + "\n");
        text.append("Access: ").append(access(entry)).append('\n');
        if (entry.getSuperClassName() != null)
        {
            text.append("Extends: ").append(entry.getSuperClassName().replace('/', '.')).append('\n');
        }
        if (!entry.getInterfaceNames().isEmpty())
        {
            text.append("Implements: ").append(String.join(", ", interfaces(entry))).append('\n');
        }
        if (withFields)
        {
            text.append("\nFields (").append(entry.getFields().size()).append("):\n");
            entry.getFields().forEach(field -> text.append(line(access(field), DescriptorParser.formatFieldDescriptor(field.getDescriptor()) + " " + field.getName())));
        }
        if (withMethods)
        {
            text.append("\nMethods (").append(entry.getMethods().size()).append("):\n");
            entry.getMethods().forEach(method -> text.append(line(access(method), DescriptorParser.formatReturnType(method.getMethodEntry().getDesc()) + " " + method.getDisplaySignature())));
        }
        return text.toString();
    }

    private static JsonObject classJson(ClassEntryModel entry, boolean withFields, boolean withMethods)
    {
        JsonObject json = new JsonObject();
        json.addProperty("name", entry.getClassName().replace('/', '.'));
        json.addProperty("access", access(entry));
        json.addProperty("superclass", entry.getSuperClassName() == null ? null : entry.getSuperClassName().replace('/', '.'));
        JsonArray interfaces = new JsonArray();
        interfaces(entry).forEach(interfaces::add);
        json.add("interfaces", interfaces);
        if (withFields)
        {
            JsonArray fields = new JsonArray();
            entry.getFields().forEach(field -> fields.add(member(access(field), field.getName(), field.getDescriptor())));
            json.add("fields", fields);
        }
        if (withMethods)
        {
            JsonArray methods = new JsonArray();
            entry.getMethods().forEach(method -> methods.add(member(access(method), method.getMethodEntry().getName(), method.getMethodEntry().getDesc())));
            json.add("methods", methods);
        }
        return json;
    }

    private static JsonObject member(String access, String name, String descriptor)
    {
        JsonObject json = new JsonObject();
        json.addProperty("access", access);
        json.addProperty("name", name);
        json.addProperty("descriptor", descriptor);
        return json;
    }

    private static String line(String access, String declaration)
    {
        return INDENT + (access + " " + declaration).trim() + "\n";
    }

    private static List<String> interfaces(ClassEntryModel entry)
    {
        return entry.getInterfaceNames().stream().map(name -> name.replace('/', '.')).collect(Collectors.toList());
    }

    private static String access(ClassEntryModel entry)
    {
        return Modifier.toString(entry.getAccessFlags() & (Modifier.classModifiers() | Modifier.INTERFACE));
    }

    private static String access(FieldEntryModel field)
    {
        return Modifier.toString(field.getAccessFlags() & Modifier.fieldModifiers());
    }

    private static String access(MethodEntryModel method)
    {
        return Modifier.toString(method.getAccessFlags() & Modifier.methodModifiers());
    }
}
