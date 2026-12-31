package com.tonic.service.mapping;

import com.tonic.model.MemberName;
import com.tonic.model.Renames;
import com.tonic.yabr.type.ClassNameMapper;
import lombok.Getter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** What classes, methods and fields are called in each namespace of a mapping file. */
public final class MappingFile
{

    /** The namespaces, in the order of the file. */
    @Getter
    private final List<String> namespaces;

    /** The internal names of each class, one for each namespace. */
    private final List<List<String>> classes = new ArrayList<>();

    private final List<Member> members = new ArrayList<>();

    MappingFile(List<String> namespaces)
    {
        this.namespaces = List.copyOf(namespaces);
    }

    void addClass(List<String> names)
    {
        classes.add(names);
    }

    /**
     * Adds a method or field.
     *
     * @param inFirst its owner and descriptor as the first namespace has them; the descriptor is empty for a field whose type the file does not tell
     * @param names its names, one for each namespace
     */
    void addMember(MemberName inFirst, List<String> names)
    {
        members.add(new Member(inFirst, names));
    }

    /**
     * Counts the classes that some program has.
     *
     * @param namespace the namespace to look at
     * @param isKnown tells whether the program has a class with an internal name
     * @return how many classes of the namespace it has
     */
    public int countClasses(String namespace, Predicate<String> isKnown)
    {
        int column = namespaces.indexOf(namespace);
        return (int) classes.stream().filter(names -> isKnown.test(names.get(column))).count();
    }

    /**
     * Counts the classes of the file.
     *
     * @return how many there are
     */
    public int getClassCount()
    {
        return classes.size();
    }

    /**
     * Lists what is called differently in two namespaces.
     *
     * @param from the namespace of the earlier names
     * @param to the namespace of the later names
     * @return the renames from one to the other
     */
    public Renames between(String from, String to)
    {
        int earlier = namespaces.indexOf(from);
        int later = namespaces.indexOf(to);
        Map<String, String> renamedClasses = new LinkedHashMap<>();
        Map<String, String> earlierNames = new HashMap<>();
        for (List<String> names : classes)
        {
            renamedClasses.put(names.get(earlier), names.get(later));
            earlierNames.put(names.get(0), names.get(earlier));
        }

        Map<MemberName, String> renamedMembers = new LinkedHashMap<>();
        for (Member member : members)
        {
            String owner = earlierNames.getOrDefault(member.inFirst.getOwner(), member.inFirst.getOwner());
            String descriptor = ClassNameMapper.mapDescriptor(member.inFirst.getDescriptor(), name -> earlierNames.getOrDefault(name, name));
            renamedMembers.put(new MemberName(owner, member.names.get(earlier), descriptor), member.names.get(later));
        }
        return new Renames(renamedClasses, renamedMembers);
    }

    private static final class Member
    {
        private final MemberName inFirst;
        private final List<String> names;

        private Member(MemberName inFirst, List<String> names)
        {
            this.inFirst = inFirst;
            this.names = names;
        }
    }
}
