package com.tonic.service.mapping;

import com.tonic.model.MemberName;
import com.tonic.model.Renames;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Mappings in the SRG format, one line for each class, field and method. Mappings of whole packages are left out. */
final class SrgMappings
{

    private static final String CLASS = "CL:";
    private static final String FIELD = "FD:";
    private static final String METHOD = "MD:";
    private static final String PACKAGE = "PK:";
    private static final List<String> KINDS = List.of(CLASS, FIELD, METHOD, PACKAGE);

    private SrgMappings()
    {
    }

    static boolean matches(List<String> lines)
    {
        return lines.stream().filter(line -> !isEmpty(line)).findFirst().filter(line -> KINDS.contains(line.trim().split("\\s+")[0])).isPresent();
    }

    private static boolean isEmpty(String line)
    {
        return line.isBlank() || line.startsWith("#");
    }

    static MappingFile parse(List<String> lines) throws IOException
    {
        MappingFile file = new MappingFile(List.of("left", "right"));
        for (int i = 0; i < lines.size(); i++)
        {
            String line = lines.get(i);
            String[] parts = line.trim().split("\\s+");
            if (isEmpty(line) || parts[0].equals(PACKAGE))
            {
                continue;
            }
            if (parts[0].equals(CLASS) && parts.length == 3)
            {
                file.addClass(List.of(parts[1], parts[2]));
            }
            else if (parts[0].equals(FIELD) && parts.length == 3)
            {
                addMember(file, parts[1], "", parts[2], i, line);
            }
            else if ((parts[0].equals(METHOD) || parts[0].equals(FIELD)) && parts.length == 5)
            {
                addMember(file, parts[1], parts[2], parts[3], i, line);
            }
            else
            {
                throw MappingFormat.unreadable(i, line);
            }
        }
        return file;
    }

    private static void addMember(MappingFile file, String left, String descriptor, String right, int index, String line) throws IOException
    {
        int end = left.lastIndexOf('/');
        if (end < 1)
        {
            throw MappingFormat.unreadable(index, line);
        }
        file.addMember(new MemberName(left.substring(0, end), left.substring(end + 1), descriptor), List.of(left.substring(end + 1), right.substring(right.lastIndexOf('/') + 1)));
    }

    static String format(Renames renames) throws IOException
    {
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> renamed : renames.getClasses().entrySet())
        {
            text.append(CLASS).append(' ').append(MappingFormat.requirePlain(renamed.getKey())).append(' ').append(MappingFormat.requirePlain(renamed.getValue())).append('\n');
        }
        for (MemberName member : renames.getMembers().keySet())
        {
            MemberName after = renames.memberAfter(member);
            text.append(member.isMethod() ? METHOD : FIELD);
            for (MemberName side : List.of(member, after))
            {
                text.append(' ').append(MappingFormat.requirePlain(side.getOwner() + "/" + side.getName())).append(' ').append(MappingFormat.requirePlain(side.getDescriptor()));
            }
            text.append('\n');
        }
        return text.toString();
    }
}
