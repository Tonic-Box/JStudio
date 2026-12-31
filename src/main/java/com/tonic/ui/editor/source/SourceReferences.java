package com.tonic.ui.editor.source;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.LineSpan;
import com.tonic.model.MemberLines;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.Symbol;
import com.tonic.util.AccessFlags;
import com.tonic.yabr.analysis.xref.Xref;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.constpool.ClassRefItem;
import com.tonic.yabr.parser.constpool.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds what the names in the source of a class stand for, by the bytecode the source was written from. That takes time and does not belong on the event thread. */
final class SourceReferences
{

    private static final Pattern IMPORT = Pattern.compile("^import\\s+([\\w$.]+)\\s*;", Pattern.MULTILINE);
    private static final String CONSTRUCTOR = "<init>";

    private final ProjectModel project;
    private final ClassPool pool;
    private final ClassEntryModel shown;
    private final MemberLines lines;
    private final String text;
    private final List<String> classNames = new ArrayList<>();

    /**
     * Prepares to look names up.
     *
     * @param project the project
     * @param shown the class whose source it is
     * @param lines where the source has the class's members and code
     * @param text the source
     */
    SourceReferences(ProjectModel project, ClassEntryModel shown, MemberLines lines, String text)
    {
        this.project = project;
        this.pool = project.getClassPool();
        this.shown = shown;
        this.lines = lines;
        this.text = text;
        classNames.add(shown.getClassName());
        classNames.addAll(lines.getNestedClassNames());
    }

    /**
     * Finds what a name stands for.
     *
     * @param name the name
     * @return the class, method or field, which need not be in the project, or null for a local variable, a keyword or a name nothing is known about
     */
    Symbol find(SourceName name)
    {
        Symbol declared = declared(name);
        if (declared != null)
        {
            return declared;
        }
        if (name.isCreated())
        {
            return type(name);
        }
        if (name.isCalled())
        {
            boolean constructor = !name.isQualified() && (name.getText().equals("super") || name.getText().equals("this"));
            return used(name, xref -> xref.isMethodRef() && xref.getTargetMember().equals(constructor ? CONSTRUCTOR : name.getText()));
        }
        Symbol field = used(name, xref -> xref.isFieldRef() && xref.getTargetMember().equals(name.getText()) && (name.isQualified() || isStatic(xref)));
        return field != null ? field : type(name);
    }

    private Symbol used(SourceName name, Predicate<Xref> wanted)
    {
        String owner = ownerOf(name);
        Set<String> owners = owner == null ? Set.of() : pool.getHierarchy().knownSupertypes(owner);
        Symbol ofOwner = owner == null ? null : nearest(name.getLine(), wanted.and(xref -> xref.getTargetClass().equals(owner) || owners.contains(xref.getTargetClass())));
        return ofOwner != null ? ofOwner : nearest(name.getLine(), wanted);
    }

    /** Names the class in front of a name, which this and super stand for as well, or null when something else is there. */
    private String ownerOf(SourceName name)
    {
        String before = name.getQualifier();
        String outer = before.endsWith(".this") ? before.substring(0, before.length() - ".this".length()) : before;
        if (outer.equals("this") || outer.equals("super"))
        {
            return innermostAt(name.getLine());
        }
        int last = outer.lastIndexOf('.');
        return outer.isEmpty() ? null : typeNamed(outer.substring(0, Math.max(last, 0)), outer.substring(last + 1));
    }

    private String innermostAt(int line)
    {
        String innermost = shown.getClassName();
        int start = 0;
        for (String className : classNames)
        {
            for (LineSpan span : lines.of(shown.getClassName(), className).getMethods().values())
            {
                if (span.contains(line) && span.getStartLine() > start)
                {
                    innermost = className;
                    start = span.getStartLine();
                }
            }
        }
        return innermost;
    }

    private Symbol declared(SourceName name)
    {
        for (String className : classNames)
        {
            ClassEntryModel entry = project.getClass(className);
            MemberLines members = lines.of(shown.getClassName(), className);
            boolean ofClass = simpleName(className).equals(name.getText());
            if (entry == null)
            {
                continue;
            }
            if (ofClass && !name.isCalled() && isOn(members.getDeclaration(), name))
            {
                return Symbol.of(className);
            }
            for (MethodEntryModel method : entry.getMethods())
            {
                boolean named = method.getName().equals(name.getText()) || ofClass && method.getName().equals(CONSTRUCTOR);
                if (named && name.isCalled() && !name.isQualified() && declares(members.getMethods().get(method.getName() + method.getDescriptor()), name))
                {
                    return Symbol.of(new MemberName(className, method.getName(), method.getDescriptor()));
                }
            }
            for (FieldEntryModel field : entry.getFields())
            {
                if (field.getName().equals(name.getText()) && !name.isCalled() && isOn(members.getFields().get(field.getName() + field.getDescriptor()), name))
                {
                    return Symbol.of(new MemberName(className, field.getName(), field.getDescriptor()));
                }
            }
        }
        return null;
    }

    private static boolean isOn(LineSpan span, SourceName name)
    {
        return span != null && span.contains(name.getLine());
    }

    /** Tells the declaration of a method from the calls inside it: it is the first line that has the name with arguments. */
    private boolean declares(LineSpan span, SourceName name)
    {
        if (!isOn(span, name))
        {
            return false;
        }
        String[] source = text.split("\n", -1);
        Pattern declaration = Pattern.compile("(?<![\\w$.])" + Pattern.quote(name.getText()) + "\\(");
        int line = span.getStartLine();
        while (line < name.getLine() && !declaration.matcher(source[line - 1]).find())
        {
            line++;
        }
        return line == name.getLine();
    }

    private boolean isStatic(Xref xref)
    {
        ClassFile owner = pool.get(xref.getTargetClass());
        FieldEntry field = owner == null ? null : owner.getField(xref.getTargetMember(), xref.getTargetDescriptor());
        return field != null && AccessFlags.isStatic(field.getAccess());
    }

    private Symbol nearest(int line, Predicate<Xref> wanted)
    {
        SourceCodeLines code = new SourceCodeLines(shown, () -> lines, () -> project);
        Xref nearest = null;
        int least = Integer.MAX_VALUE;
        for (String className : classNames)
        {
            for (Xref xref : project.xrefDatabase().getRefsFromClass(className))
            {
                if (xref.getSourceMethod() == null || !wanted.test(xref))
                {
                    continue;
                }
                MemberName caller = new MemberName(className, xref.getSourceMethod(), xref.getSourceMethodDesc());
                int distance = Math.abs(code.lineOf(new CodePlace(caller, xref.getBytecodeOffset())) - line);
                if (nearest == null || distance < least)
                {
                    nearest = xref;
                    least = distance;
                }
            }
        }
        return nearest == null ? null : Symbol.of(new MemberName(nearest.getTargetClass(), nearest.getTargetMember(), nearest.getTargetDescriptor()));
    }

    private Symbol type(SourceName name)
    {
        String found = typeNamed(name.getQualifier(), name.getText());
        return found == null ? null : Symbol.of(found);
    }

    private String typeNamed(String qualifier, String simple)
    {
        if (qualifier.isEmpty())
        {
            return simpleType(simple);
        }
        String qualified = qualifiedType(qualifier + "." + simple);
        if (qualified != null)
        {
            return qualified;
        }
        String outer = simpleType(qualifier.substring(qualifier.lastIndexOf('.') + 1));
        String nested = outer + "$" + simple;
        return outer != null && pool.get(nested) != null ? nested : simpleType(simple);
    }

    private String qualifiedType(String dotted)
    {
        String candidate = dotted.replace('.', '/');
        while (pool.get(candidate) == null)
        {
            int last = candidate.lastIndexOf('/');
            if (last < 0)
            {
                return null;
            }
            candidate = candidate.substring(0, last) + "$" + candidate.substring(last + 1);
        }
        return candidate;
    }

    private String simpleType(String simple)
    {
        for (String className : classNames)
        {
            if (simpleName(className).equals(simple))
            {
                return className;
            }
        }
        Matcher imported = IMPORT.matcher(text);
        while (imported.find())
        {
            if (imported.group(1).endsWith("." + simple))
            {
                return qualifiedType(imported.group(1));
            }
        }
        for (String className : classNames)
        {
            ClassEntryModel entry = project.getClass(className);
            for (Item<?> item : entry == null ? List.<Item<?>>of() : entry.getClassFile().getConstPool().getItems())
            {
                if (item instanceof ClassRefItem && simpleName(((ClassRefItem) item).getClassName()).equals(simple))
                {
                    return ((ClassRefItem) item).getClassName();
                }
            }
        }
        String beside = shown.getClassName().substring(0, shown.getClassName().lastIndexOf('/') + 1) + simple;
        return pool.get(beside) != null ? beside : pool.get("java/lang/" + simple) != null ? "java/lang/" + simple : null;
    }

    private static String simpleName(String className)
    {
        return className.substring(Math.max(className.lastIndexOf('/'), className.lastIndexOf('$')) + 1);
    }
}
