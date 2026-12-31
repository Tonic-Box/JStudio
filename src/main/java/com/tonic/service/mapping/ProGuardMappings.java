package com.tonic.service.mapping;

import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.util.DescriptorParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Mappings as ProGuard and R8 write them: the readable name first, members under their class, types as in Java source. */
final class ProGuardMappings
{

    private static final Pattern CLASS = Pattern.compile("(\\S+) -> (\\S+):");
    private static final Pattern FIELD = Pattern.compile("\\s+(\\S+) (\\S+) -> (\\S+)");
    private static final Pattern METHOD = Pattern.compile("\\s+(?:(\\d+:\\d+):)?(\\S+) ([^\\s(]+)\\(([^\\s)]*)\\)[:\\d]* -> (\\S+)");
    private static final Map<String, String> PRIMITIVES = Map.of("void", "V", "boolean", "Z", "byte", "B", "char", "C", "short", "S", "int", "I", "long", "J", "float", "F", "double", "D");

    private ProGuardMappings()
    {
    }

    static boolean matches(List<String> lines)
    {
        return lines.stream().filter(line -> !isEmpty(line)).findFirst().filter(line -> CLASS.matcher(line).matches()).isPresent();
    }

    private static boolean isEmpty(String line)
    {
        return line.isBlank() || line.trim().startsWith("#");
    }

    static MappingFile parse(List<String> lines) throws IOException
    {
        MappingFile file = new MappingFile(List.of("original", "obfuscated"));
        String owner = null;
        Matcher waiting = null;
        for (int i = 0; i < lines.size(); i++)
        {
            String line = lines.get(i);
            Matcher type = CLASS.matcher(line);
            Matcher method = METHOD.matcher(line);
            Matcher field = FIELD.matcher(line);
            if (isEmpty(line))
            {
                continue;
            }
            if (waiting != null && !(method.matches() && isAround(method, waiting)))
            {
                addMethod(file, owner, waiting);
            }
            waiting = null;
            if (type.matches())
            {
                owner = type.group(1).replace('.', '/');
                file.addClass(List.of(owner, type.group(2).replace('.', '/')));
            }
            else if (owner != null && method.matches())
            {
                waiting = method;
            }
            else if (owner != null && field.matches())
            {
                file.addMember(new MemberName(owner, field.group(2), descriptorOf(field.group(1))), List.of(field.group(2), field.group(3)));
            }
            else
            {
                throw MappingFormat.unreadable(i, line);
            }
        }
        if (waiting != null)
        {
            addMethod(file, owner, waiting);
        }
        return file;
    }

    /** Lines for the same lines of the same method tell what was inlined there, from the inside out. Only the last is the method itself. */
    private static boolean isAround(Matcher method, Matcher before)
    {
        return method.group(1) != null && method.group(1).equals(before.group(1)) && method.group(5).equals(before.group(5));
    }

    /** A name with a class in front is of a method that came from there, so the class has it under no original name. */
    private static void addMethod(MappingFile file, String owner, Matcher method)
    {
        String name = method.group(3);
        if (name.indexOf('.') < 0)
        {
            String parameters = method.group(4).isEmpty() ? "" : List.of(method.group(4).split(",")).stream().map(ProGuardMappings::descriptorOf).collect(Collectors.joining());
            file.addMember(new MemberName(owner, name, "(" + parameters + ")" + descriptorOf(method.group(2))), List.of(name, method.group(5)));
        }
    }

    private static String descriptorOf(String type)
    {
        int end = type.indexOf('[');
        String element = end < 0 ? type : type.substring(0, end);
        String dimensions = end < 0 ? "" : "[".repeat((type.length() - end) / 2);
        String primitive = PRIMITIVES.get(element);
        return dimensions + (primitive != null ? primitive : "L" + element.replace('.', '/') + ";");
    }

    static String format(Renames renames) throws IOException
    {
        Renames back = renames.reversed();
        Map<String, List<MemberName>> membersOf = new TreeMap<>();
        back.getClasses().keySet().forEach(className -> membersOf.put(className, new ArrayList<>()));
        back.getMembers().keySet().forEach(member -> membersOf.computeIfAbsent(member.getOwner(), owner -> new ArrayList<>()).add(member));

        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, List<MemberName>> type : membersOf.entrySet())
        {
            text.append(dotted(type.getKey())).append(" -> ").append(dotted(back.classAfter(type.getKey()))).append(":\n");
            for (MemberName member : type.getValue())
            {
                text.append("    ").append(declaration(member)).append(" -> ").append(MappingFormat.requirePlain(back.getMembers().get(member))).append('\n');
            }
        }
        return text.toString();
    }

    private static String declaration(MemberName member) throws IOException
    {
        String name = MappingFormat.requirePlain(member.getName());
        if (!member.isMethod())
        {
            return typeOf(member.getDescriptor()) + " " + name;
        }
        List<String> parameters = new ArrayList<>();
        for (String parameter : DescriptorParser.parameterDescriptors(member.getDescriptor()))
        {
            parameters.add(typeOf(parameter));
        }
        return typeOf(DescriptorParser.returnDescriptor(member.getDescriptor())) + " " + name + "(" + String.join(",", parameters) + ")";
    }

    private static String typeOf(String descriptor) throws IOException
    {
        int dimensions = descriptor.lastIndexOf('[') + 1;
        String element = descriptor.substring(dimensions);
        for (Map.Entry<String, String> primitive : PRIMITIVES.entrySet())
        {
            if (primitive.getValue().equals(element))
            {
                return primitive.getKey() + "[]".repeat(dimensions);
            }
        }
        return dotted(element.substring(1, element.length() - 1)) + "[]".repeat(dimensions);
    }

    private static String dotted(String className) throws IOException
    {
        return MappingFormat.requirePlain(className).replace('/', '.');
    }
}
