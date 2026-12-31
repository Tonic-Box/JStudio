package com.tonic.model;

import com.google.gson.annotations.JsonAdapter;
import com.tonic.yabr.type.ClassNameMapper;
import lombok.Getter;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** What the classes and members that were renamed between two states of a project are called in the later one, by what they are called in the earlier one. */
@Getter
@JsonAdapter(RenamesAdapter.class)
public final class Renames
{

    /** No renames. */
    public static final Renames NONE = new Renames(Map.of(), Map.of());

    /** The later internal name of each renamed class, by its earlier one. */
    private final Map<String, String> classes;

    /** The later name of each renamed method and field, by its earlier full name. */
    private final Map<MemberName, String> members;

    /**
     * Creates the renames, leaving out those to the same name.
     *
     * @param classes the later internal name of each renamed class, by its earlier one
     * @param members the later name of each renamed method and field, by its earlier full name
     */
    public Renames(Map<String, String> classes, Map<MemberName, String> members)
    {
        Map<String, String> renamedClasses = new LinkedHashMap<>(classes);
        renamedClasses.entrySet().removeIf(renamed -> renamed.getKey().equals(renamed.getValue()));
        Map<MemberName, String> renamedMembers = new LinkedHashMap<>(members);
        renamedMembers.entrySet().removeIf(renamed -> renamed.getKey().getName().equals(renamed.getValue()));
        this.classes = Collections.unmodifiableMap(renamedClasses);
        this.members = Collections.unmodifiableMap(renamedMembers);
    }

    /**
     * Reports whether nothing was renamed.
     *
     * @return true when no class or member was
     */
    public boolean isEmpty()
    {
        return classes.isEmpty() && members.isEmpty();
    }

    /**
     * Follows a class.
     *
     * @param internalName the earlier internal name
     * @return the later one
     */
    public String classAfter(String internalName)
    {
        return classes.getOrDefault(internalName, internalName);
    }

    /**
     * Follows a method or field, whose owner and descriptor may name renamed classes.
     *
     * @param member the earlier full name
     * @return the later one
     */
    public MemberName memberAfter(MemberName member)
    {
        return new MemberName(classAfter(member.getOwner()), members.getOrDefault(member, member.getName()), ClassNameMapper.mapDescriptor(member.getDescriptor(), this::classAfter));
    }

    /**
     * Joins these renames with the ones that came after them. What is only in the state between them is left out.
     *
     * @param next the renames from the later state of these to one after it
     * @return the renames from the earlier state of these to the later one of the others
     */
    public Renames then(Renames next)
    {
        if (isEmpty())
        {
            return next;
        }
        if (next.isEmpty())
        {
            return this;
        }

        Map<String, String> joinedClasses = new LinkedHashMap<>();
        classes.forEach((earlier, between) -> joinedClasses.put(earlier, next.classAfter(between)));
        Set<String> followedClasses = new HashSet<>(classes.values());
        next.classes.forEach((between, later) ->
        {
            if (!followedClasses.contains(between))
            {
                joinedClasses.putIfAbsent(between, later);
            }
        });

        Map<MemberName, String> joinedMembers = new LinkedHashMap<>();
        Set<MemberName> followedMembers = new HashSet<>();
        members.keySet().forEach(earlier ->
        {
            MemberName between = memberAfter(earlier);
            followedMembers.add(between);
            joinedMembers.put(earlier, next.memberAfter(between).getName());
        });
        Renames back = new Renames(reversedClasses(), Map.of());
        next.members.forEach((between, later) ->
        {
            if (!followedMembers.contains(between))
            {
                joinedMembers.putIfAbsent(back.memberAfter(between), later);
            }
        });
        return new Renames(joinedClasses, joinedMembers);
    }

    /**
     * Turns the renames around.
     *
     * @return the renames from the later state to the earlier one
     */
    public Renames reversed()
    {
        Map<MemberName, String> reversedMembers = new LinkedHashMap<>();
        members.keySet().forEach(earlier -> reversedMembers.put(memberAfter(earlier), earlier.getName()));
        return new Renames(reversedClasses(), reversedMembers);
    }

    private Map<String, String> reversedClasses()
    {
        Map<String, String> reversed = new LinkedHashMap<>();
        classes.forEach((earlier, later) -> reversed.put(later, earlier));
        return reversed;
    }
}
