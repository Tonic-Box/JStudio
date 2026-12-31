package com.tonic.service;

import com.tonic.model.MemberName;
import com.tonic.model.ProjectModel;
import com.tonic.model.Snapshot;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.renamer.Renamer;
import com.tonic.util.AccessFlags;
import com.tonic.yabr.parser.MissingClassPolicy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Renames a project's classes, methods and fields to generic names, giving each override family one name and leaving what a library, the JVM or native code finds by name untouched. */
public final class NameDeobfuscator
{

    private static final Set<String> REFLECTIVE_METHODS = Set.of("<init>", "<clinit>", "main", "readObject", "writeObject", "readObjectNoData", "readResolve", "writeReplace");
    private static final Set<String> REFLECTIVE_FIELDS = Set.of("serialVersionUID");
    private static final List<String> LIBRARY_PACKAGES = List.of("java/", "javax/", "sun/", "com/sun/", "jdk/", "org/w3c/", "org/xml/", "org/ietf/");

    private final ProjectModel project;
    private final boolean renameClasses;
    private final boolean renameMethods;
    private final boolean renameFields;
    private final boolean skipLibraryPackages;
    private final Consumer<String> log;

    /**
     * Configures a rename of a project.
     *
     * @param project the project to rename
     * @param renameClasses whether to rename classes
     * @param renameMethods whether to rename methods
     * @param renameFields whether to rename fields
     * @param skipLibraryPackages whether classes in JDK and standard library packages are left alone
     * @param log told of each planned rename
     */
    public NameDeobfuscator(ProjectModel project, boolean renameClasses, boolean renameMethods, boolean renameFields, boolean skipLibraryPackages, Consumer<String> log)
    {
        this.project = project;
        this.renameClasses = renameClasses;
        this.renameMethods = renameMethods;
        this.renameFields = renameFields;
        this.skipLibraryPackages = skipLibraryPackages;
        this.log = log;
    }

    /** How many classes, method families and fields were renamed. */
    @Getter
    @RequiredArgsConstructor(access = AccessLevel.PACKAGE)
    public static final class Result
    {
        private final int classes;
        private final int methods;
        private final int fields;
    }

    /**
     * Plans every rename and applies them as one edit of the project.
     *
     * @param missing whether to rename when classes the renames may concern are missing
     * @return what was renamed
     * @throws MissingClassesException if that is all that stands against the renames and they are not to be made then
     * @throws com.tonic.yabr.renamer.exception.RenameException if the renamer rejects or fails to apply the mappings
     */
    public Result apply(MissingClassPolicy missing)
    {
        ClassPool pool = project.getClassPool();
        Renamer renamer = new Renamer(pool);
        LibraryOverrides libraryOverrides = new LibraryOverrides(project);
        Set<String> userClasses = project.getUserClassNames();

        List<String> classes = new ArrayList<>(userClasses);
        classes.sort(String::compareTo);
        classes.removeIf(name -> pool.get(name) == null || (skipLibraryPackages && isLibraryPackage(name)));

        FreeNames classNames = new FreeNames();
        FreeNames methodNames = new FreeNames();
        FreeNames fieldNames = new FreeNames();
        for (ClassFile cf : pool.getClasses())
        {
            classNames.take(cf.getClassName());
            cf.getMethods().forEach(method -> methodNames.take(method.getName()));
            cf.getFields().forEach(field -> fieldNames.take(field.getName()));
        }

        for (String className : classes)
        {
            ClassFile cf = pool.get(className);

            if (renameClasses && cf.getMethods().stream().noneMatch(method -> AccessFlags.isNative(method.getAccess())))
            {
                String newName = classNames.next(packageOf(className) + "Class");
                renamer.mapClass(className, newName);
                log.accept("Class: " + className + " -> " + newName);
            }

            if (renameFields)
            {
                for (FieldEntry field : cf.getFields())
                {
                    if (REFLECTIVE_FIELDS.contains(field.getName()))
                    {
                        continue;
                    }
                    String newName = fieldNames.next("field");
                    renamer.mapField(className, field.getName(), field.getDesc(), newName);
                    log.accept("Field: " + className + "." + field.getName() + " -> " + newName);
                }
            }
        }

        if (renameMethods)
        {
            for (Set<MethodEntry> family : renamer.missingClasses(MissingClassPolicy.ASSUME_OBJECT_SUBCLASS).findRenameableMethods())
            {
                MethodEntry method = family.iterator().next();
                if (family.stream().allMatch(member -> isRenameable(member, libraryOverrides)))
                {
                    String newName = methodNames.next("method");
                    renamer.mapMethodInHierarchy(method.getOwnerName(), method.getName(), method.getDesc(), newName);
                    log.accept("Method: " + method.getOwnerName() + "." + method.getName() + method.getDesc() + " -> " + newName + (family.size() > 1 ? " (" + family.size() + " classes)" : ""));
                }
            }
        }

        log.accept("Applying " + renamer.getMappings().size() + " mappings...");
        ProjectRenames.Outcome outcome = ProjectEdits.apply(this, project, "Deobfuscate names", Snapshot.Trigger.DEOBFUSCATE, edited -> ProjectRenames.applyFitting(edited, renamer, missing));
        outcome.getReasons().forEach(reason -> log.accept("Left out: " + reason));

        Map<MemberName, String> members = outcome.getRenames().getMembers();
        int methods = (int) members.entrySet().stream().filter(renamed -> renamed.getKey().isMethod()).map(Map.Entry::getValue).distinct().count();
        int fields = (int) members.keySet().stream().filter(Predicate.not(MemberName::isMethod)).count();
        return new Result(outcome.getRenames().getClasses().size(), methods, fields);
    }

    private boolean isRenameable(MethodEntry method, LibraryOverrides libraryOverrides)
    {
        String owner = method.getOwnerName();
        boolean isFoundByName = AccessFlags.isNative(method.getAccess()) || isReflectiveMethod(project.getClassPool().get(owner), method.getName(), method.getDesc());
        return !isFoundByName && !(skipLibraryPackages && isLibraryPackage(owner)) && !libraryOverrides.overridesLibrary(owner, method.getName(), method.getDesc());
    }

    private static boolean isReflectiveMethod(ClassFile cf, String name, String descriptor)
    {
        if (REFLECTIVE_METHODS.contains(name))
        {
            return true;
        }
        return AccessFlags.isEnum(cf.getAccess()) && (name.equals("values") || (name.equals("valueOf") && descriptor.startsWith("(Ljava/lang/String;)")));
    }

    private static String packageOf(String className)
    {
        int lastSlash = className.lastIndexOf('/');
        return lastSlash >= 0 ? className.substring(0, lastSlash + 1) : "";
    }

    private static boolean isLibraryPackage(String className)
    {
        for (String prefix : LIBRARY_PACKAGES)
        {
            if (className.startsWith(prefix))
            {
                return true;
            }
        }
        return false;
    }

    /** Hands out numbered names that nothing has yet. */
    private static final class FreeNames
    {

        private final Set<String> taken = new HashSet<>();
        private final Map<String, Integer> lastNumbers = new HashMap<>();

        private void take(String name)
        {
            taken.add(name);
        }

        private String next(String prefix)
        {
            String name;
            do
            {
                name = prefix + lastNumbers.merge(prefix, 1, Integer::sum);
            }
            while (taken.contains(name));
            return name;
        }
    }
}
