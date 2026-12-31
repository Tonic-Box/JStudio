package com.tonic.ui.editor.source;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.LineSpan;
import com.tonic.model.MemberLines;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.debug.StatementLines;
import com.tonic.ui.debug.CodeLines;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.function.Supplier;

/** Finds code by the lines of a class's source, which shows the classes declared inside it as well. */
final class SourceCodeLines implements CodeLines
{
    private final ClassEntryModel classEntry;
    private final Supplier<MemberLines> lines;
    private final Supplier<ProjectModel> project;
    private final Map<MemberName, StatementLines> statements = new HashMap<>();
    private MemberLines known;

    SourceCodeLines(ClassEntryModel classEntry, Supplier<MemberLines> lines, Supplier<ProjectModel> project)
    {
        this.classEntry = classEntry;
        this.lines = lines;
        this.project = project;
    }

    private MemberLines current()
    {
        MemberLines now = lines.get();
        if (now != known)
        {
            statements.clear();
            known = now;
        }
        return now;
    }

    @Override
    public List<CodePlace> placesAt(int line)
    {
        List<MemberName> methods = new ArrayList<>();
        MemberName innermost = findMethods(classEntry.getClassName(), current(), line, methods);
        List<CodePlace> places = new ArrayList<>();
        for (MemberName method : innermost == null ? methods : List.of(innermost))
        {
            StatementLines code = statementsOf(method);
            if (code != null)
            {
                code.startOf(line).ifPresent(offset -> places.add(new CodePlace(method, offset)));
            }
        }
        return places;
    }

    private static MemberName findMethods(String className, MemberLines within, int line, List<MemberName> methods)
    {
        MemberName innermost = null;
        int start = 0;
        for (Map.Entry<String, NavigableMap<Integer, Integer>> code : within.getCode().entrySet())
        {
            if (!code.getValue().containsValue(line))
            {
                continue;
            }
            String key = code.getKey();
            int descriptor = key.indexOf('(');
            MemberName method = new MemberName(className, key.substring(0, descriptor), key.substring(descriptor));
            methods.add(method);
            LineSpan span = within.getMethods().get(key);
            if (span != null && span.contains(line) && span.getStartLine() > start)
            {
                innermost = method;
                start = span.getStartLine();
            }
        }
        for (Map.Entry<String, MemberLines> nested : within.getNested().entrySet())
        {
            MemberName inside = findMethods(nested.getKey(), nested.getValue(), line, methods);
            innermost = inside != null ? inside : innermost;
        }
        return innermost;
    }

    @Override
    public int lineOf(CodePlace place)
    {
        StatementLines code = statementsOf(place.getMethod());
        return code == null ? -1 : code.lineAt(place.getOffset());
    }

    StatementLines statementsOf(MemberName method)
    {
        MemberLines owner = current().of(classEntry.getClassName(), method.getOwner());
        NavigableMap<Integer, Integer> code = owner == null ? null : owner.getCode().get(keyOf(method));
        return code == null || code.isEmpty() ? null : statements.computeIfAbsent(method, name -> divide(name, code));
    }

    private StatementLines divide(MemberName name, NavigableMap<Integer, Integer> code)
    {
        ClassEntryModel owner = name.getOwner().equals(classEntry.getClassName()) ? classEntry : project.get().getClass(name.getOwner());
        MethodEntryModel method = owner == null ? null : owner.getMethod(name.getName(), name.getDescriptor());
        return method == null || method.getMethodEntry().getCodeAttribute() == null ? null : new StatementLines(method.getMethodEntry(), code);
    }

    int declarationOf(MemberName method)
    {
        MemberLines owner = current().of(classEntry.getClassName(), method.getOwner());
        LineSpan span = owner == null ? null : owner.getMethods().get(keyOf(method));
        return span == null ? -1 : span.getStartLine();
    }

    private static String keyOf(MemberName method)
    {
        return method.getName() + method.getDescriptor();
    }

    boolean shows(String className)
    {
        return current().of(classEntry.getClassName(), className) != null;
    }
}
