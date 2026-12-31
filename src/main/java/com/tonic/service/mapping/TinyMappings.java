package com.tonic.service.mapping;

import com.tonic.model.MemberName;
import com.tonic.model.Renames;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Mappings in version 2 of the Tiny format, whose columns are namespaces. Comments and the names of parameters and local variables are left out. */
final class TinyMappings
{

    private static final String HEADER = "tiny\t2\t";
    private static final String ESCAPED = "\tescaped-names";
    private static final int FIRST_NAMESPACE = 3;
    private static final String ESCAPED_CHARACTERS = "\\\n\r\t\0";
    private static final String ESCAPE_LETTERS = "\\nrt0";

    private TinyMappings()
    {
    }

    static boolean matches(List<String> lines)
    {
        return !lines.isEmpty() && lines.get(0).startsWith(HEADER) && lines.get(0).split("\t").length > FIRST_NAMESPACE + 1;
    }

    static MappingFile parse(List<String> lines) throws IOException
    {
        List<String> header = List.of(lines.get(0).split("\t"));
        MappingFile file = new MappingFile(header.subList(FIRST_NAMESPACE, header.size()));
        boolean isEscaped = false;
        String owner = null;
        for (int i = 1; i < lines.size(); i++)
        {
            String line = lines.get(i);
            if (line.startsWith("c\t"))
            {
                List<String> names = names(file, line.split("\t", -1), 1, isEscaped, i);
                owner = names.get(0);
                file.addClass(names);
            }
            else if (owner == null)
            {
                isEscaped |= line.equals(ESCAPED);
            }
            else if (line.startsWith("\tm\t") || line.startsWith("\tf\t"))
            {
                String[] parts = line.split("\t", -1);
                List<String> names = names(file, parts, 3, isEscaped, i);
                file.addMember(new MemberName(owner, names.get(0), plain(parts[2], isEscaped)), names);
            }
        }
        return file;
    }

    /** A name that is left empty is the one of the first namespace. */
    private static List<String> names(MappingFile file, String[] parts, int start, boolean isEscaped, int index) throws IOException
    {
        if (parts.length <= start || parts[start].isEmpty())
        {
            throw MappingFormat.unreadable(index, String.join("\t", parts));
        }
        List<String> names = new ArrayList<>();
        for (int i = start; i < start + file.getNamespaces().size(); i++)
        {
            names.add(plain(i < parts.length && !parts[i].isEmpty() ? parts[i] : parts[start], isEscaped));
        }
        return names;
    }

    private static String plain(String name, boolean isEscaped)
    {
        if (!isEscaped || name.indexOf('\\') < 0)
        {
            return name;
        }
        StringBuilder plain = new StringBuilder();
        for (int i = 0; i < name.length(); i++)
        {
            int letter = name.charAt(i) == '\\' && i + 1 < name.length() ? ESCAPE_LETTERS.indexOf(name.charAt(i + 1)) : -1;
            plain.append(letter < 0 ? name.charAt(i) : ESCAPED_CHARACTERS.charAt(letter));
            i += letter < 0 ? 0 : 1;
        }
        return plain.toString();
    }

    private static String escaped(String name)
    {
        StringBuilder escaped = new StringBuilder();
        for (char c : name.toCharArray())
        {
            int letter = ESCAPED_CHARACTERS.indexOf(c);
            escaped.append(letter < 0 ? String.valueOf(c) : "\\" + ESCAPE_LETTERS.charAt(letter));
        }
        return escaped.toString();
    }

    static String format(Renames renames)
    {
        Map<String, List<MemberName>> membersOf = new LinkedHashMap<>();
        renames.getClasses().keySet().forEach(className -> membersOf.put(className, new ArrayList<>()));
        renames.getMembers().keySet().forEach(member -> membersOf.computeIfAbsent(member.getOwner(), owner -> new ArrayList<>()).add(member));

        StringBuilder text = new StringBuilder();
        membersOf.forEach((className, members) ->
        {
            text.append(row("c", className, renames.classAfter(className)));
            for (MemberName member : members)
            {
                text.append(row("\t" + (member.isMethod() ? "m" : "f"), member.getDescriptor(), member.getName(), renames.getMembers().get(member)));
            }
        });
        return HEADER + "0\tofficial\tnamed\n" + (text.indexOf("\\") < 0 ? "" : ESCAPED + "\n") + text;
    }

    private static String row(String kind, String... names)
    {
        StringBuilder row = new StringBuilder(kind);
        for (String name : names)
        {
            row.append('\t').append(escaped(name));
        }
        return row.append('\n').toString();
    }
}
