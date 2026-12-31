package com.tonic.service.live;

import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Renames;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.MissingClassPolicy;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.Utf8Item;
import com.tonic.yabr.renamer.Renamer;
import lombok.Getter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The names a project's classes and members have in a JVM that runs them. The JVM keeps the names it started with, whatever is renamed in the project later. */
public final class LiveNames
{

    private static final Pattern OBJECT = Pattern.compile("([^\"'\\[@]+)((?:\\[.*)?@[0-9a-f]+)");
    private static final Pattern CONSTANT = Pattern.compile("([^\"'\\[@]+)\\.([^\"'.]+)");
    private static final Pattern IN_DESCRIPTOR = Pattern.compile("L([^;<>:()\\[]+)");

    @Getter
    private final ProjectModel project;
    private final Renames atStart;
    private Renames followed;
    private Renames sinceStart = Renames.NONE;

    /**
     * Takes the names a project has now for those in the JVM.
     *
     * @param project the project the JVM is started from or that was read from it
     */
    public LiveNames(ProjectModel project)
    {
        this.project = project;
        this.atStart = project.getRenamesSinceOpened();
        this.followed = atStart;
    }

    /**
     * Follows the names of the JVM to the project.
     *
     * @return what was renamed since the JVM started
     */
    public synchronized Renames toProject()
    {
        Renames now = project.getRenamesSinceOpened();
        if (now != followed)
        {
            sinceStart = atStart.reversed().then(now);
            followed = now;
        }
        return sinceStart;
    }

    /**
     * Follows the names of the project to the JVM.
     *
     * @return the renames that lead back to the names the JVM knows
     */
    public Renames toJvm()
    {
        return toProject().reversed();
    }

    /**
     * Names a method the way the project does. A stack frame does not tell which of the methods of one name it means, so the name is kept where they were renamed differently.
     *
     * @param classInJvm the internal name of its class in the JVM
     * @param name its name in the JVM
     * @return its name in the project
     */
    public String methodInProject(String classInJvm, String name)
    {
        Set<String> names = new HashSet<>();
        toProject().getMembers().forEach((member, later) ->
        {
            if (member.isMethod() && member.getOwner().equals(classInJvm) && member.getName().equals(name))
            {
                names.add(later);
            }
        });
        return names.size() == 1 ? names.iterator().next() : name;
    }

    /**
     * Names the class of an object or enum constant the way the project does.
     *
     * @param value a value as the JVM describes it, such as a.B@1f, a.B[3]@1f, a.B.FIRST, 5 or "text"
     * @return the same value under the names of the project
     */
    public String valueInProject(String value)
    {
        Matcher object = OBJECT.matcher(value);
        if (object.matches())
        {
            String type = object.group(1).replace('.', '/');
            String inProject = toProject().classAfter(type);
            return inProject.equals(type) ? value : inProject.replace('/', '.') + object.group(2);
        }
        Matcher constant = CONSTANT.matcher(value);
        if (constant.matches())
        {
            String type = constant.group(1).replace('.', '/');
            MemberName inProject = toProject().memberAfter(new MemberName(type, constant.group(2), "L" + type + ";"));
            return inProject.getOwner().replace('/', '.') + "." + inProject.getName();
        }
        return value;
    }

    /**
     * Rewrites classes of the project to the names the JVM knows.
     *
     * @param classes the classes, which are left as they are
     * @return the classes to give to the JVM
     * @throws IOException if a class cannot be written
     */
    public List<ClassFile> forJvm(Collection<ClassFile> classes) throws IOException
    {
        return renamed(classes, toJvm(), names ->
        {
            List<ClassFile> found = new ArrayList<>();
            for (String name : names)
            {
                if (project.getClass(name) != null)
                {
                    found.add(project.getClass(name).getClassFile());
                }
            }
            return found;
        });
    }

    /**
     * Rewrites classes of the JVM to the names the project uses.
     *
     * @param classes the classes, which are left as they are
     * @param jvm looks up further classes of the JVM
     * @return the classes to add to the project
     * @throws IOException if a class cannot be written or looked up
     */
    public List<ClassFile> forProject(Collection<ClassFile> classes, Lookup jvm) throws IOException
    {
        return renamed(classes, toProject(), jvm);
    }

    private static List<ClassFile> renamed(Collection<ClassFile> classes, Renames renames, Lookup others) throws IOException
    {
        if (renames.isEmpty())
        {
            return List.copyOf(classes);
        }
        ClassPool pool = new ClassPool();
        List<ClassFile> copies = new ArrayList<>();
        Set<String> wanted = new HashSet<>();
        for (ClassFile given : classes)
        {
            ClassFile copy = pool.loadClass(given.write());
            copies.add(copy);
            wanted.addAll(mentionedIn(copy));
        }
        addWithParents(pool, wanted, others);

        Renamer renamer = new Renamer(pool).missingClasses(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS);
        renames.getClasses().forEach((from, to) ->
        {
            if (pool.get(from) != null)
            {
                renamer.mapClass(from, to);
            }
        });
        renames.getMembers().forEach((member, to) -> addMember(renamer, pool, member, to));
        renamer.applyUnsafe();
        return copies;
    }

    private static void addMember(Renamer renamer, ClassPool pool, MemberName member, String newName)
    {
        if (pool.get(member.getOwner()) == null)
        {
            return;
        }
        if (member.isMethod())
        {
            renamer.mapMethodInHierarchy(member.getOwner(), member.getName(), member.getDescriptor(), newName);
        }
        else
        {
            renamer.mapField(member.getOwner(), member.getName(), member.getDescriptor(), newName);
        }
    }

    /** Adds classes and all those above them, as a member may be declared in any of these. */
    private static void addWithParents(ClassPool pool, Set<String> names, Lookup others) throws IOException
    {
        Set<String> asked = new HashSet<>();
        Set<String> open = new HashSet<>(names);
        open.removeIf(name -> pool.get(name) != null);
        while (!open.isEmpty())
        {
            asked.addAll(open);
            Set<String> parents = new HashSet<>();
            for (ClassFile found : others.find(open))
            {
                if (pool.get(found.getClassName()) == null)
                {
                    ClassFile copy = pool.loadClass(found.write());
                    parents.addAll(copy.getInterfaceNames());
                    parents.add(copy.getSuperClassName());
                }
            }
            parents.removeIf(name -> name == null || pool.get(name) != null || asked.contains(name));
            open = parents;
        }
    }

    private static Set<String> mentionedIn(ClassFile classFile)
    {
        Set<String> names = new HashSet<>();
        for (Item<?> item : classFile.getConstPool().getItems())
        {
            if (item instanceof Utf8Item)
            {
                String text = ((Utf8Item) item).getValue();
                names.add(text);
                Matcher inDescriptor = IN_DESCRIPTOR.matcher(text);
                while (inDescriptor.find())
                {
                    names.add(inDescriptor.group(1));
                }
            }
        }
        return names;
    }

    /** Looks up classes of the side the names are translated from. */
    @FunctionalInterface
    public interface Lookup
    {
        /**
         * Finds classes.
         *
         * @param names texts that may be internal class names
         * @return the classes there are
         * @throws IOException if they cannot be read
         */
        Collection<ClassFile> find(Set<String> names) throws IOException;
    }
}
