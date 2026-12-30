package com.tonic.ui.editor.source;

import com.tonic.service.Decompilers;
import com.tonic.yabr.analysis.source.decompile.DecompileResult;
import com.tonic.model.ClassEntryModel;
import com.tonic.ui.debug.Breakpoint;
import com.tonic.ui.debug.BreakpointMapper;

import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;

/** Maps the lines of a class's source to breakpoints in the class and in the classes its source shows inside it. */
final class SourceBreakpointMapper implements BreakpointMapper
{

    private final ClassEntryModel classEntry;

    SourceBreakpointMapper(ClassEntryModel classEntry)
    {
        this.classEntry = classEntry;
    }

    @Override
    public Set<String> classNames()
    {
        Set<String> names = lineMaps().keySet();
        return names.isEmpty() ? Set.of(dotted(classEntry.getClassName())) : names;
    }

    private Map<String, Map<String, NavigableMap<Integer, Integer>>> lineMaps()
    {
        if (classEntry.getSourceLineMaps() == null)
        {
            try
            {
                classEntry.setDecompilationCache(Decompilers.of(classEntry.getClassFile()).decompileWithLineMap());
            }
            catch (Exception ignored)
            {
                return Map.of();
            }
        }
        Map<String, Map<String, NavigableMap<Integer, Integer>>> maps = new HashMap<>();
        maps.put(dotted(classEntry.getClassName()), classEntry.getSourceLineMaps());
        addLineMaps(classEntry.getNestedDecompilations(), maps);
        return maps;
    }

    private static void addLineMaps(Map<String, DecompileResult> nested, Map<String, Map<String, NavigableMap<Integer, Integer>>> maps)
    {
        nested.forEach((name, result) ->
        {
            maps.put(dotted(name), result.getLineMaps());
            addLineMaps(result.getNested(), maps);
        });
    }

    private static String dotted(String internalName)
    {
        return internalName.replace('/', '.');
    }

    @Override
    public Breakpoint breakpointAtLine(int line)
    {
        Breakpoint first = null;
        for (Map.Entry<String, Map<String, NavigableMap<Integer, Integer>>> shown : lineMaps().entrySet())
        {
            for (Map.Entry<String, NavigableMap<Integer, Integer>> method : shown.getValue().entrySet())
            {
                int paren = method.getKey().indexOf('(');
                for (Map.Entry<Integer, Integer> e : method.getValue().entrySet())
                {
                    if (e.getValue() == line && paren > 0 && (first == null || e.getKey() < first.pc))
                    {
                        first = new Breakpoint(shown.getKey(), method.getKey().substring(0, paren), method.getKey().substring(paren), e.getKey());
                    }
                }
            }
        }
        return first;
    }

    @Override
    public int lineForBreakpoint(Breakpoint bp)
    {
        NavigableMap<Integer, Integer> lines = lineMaps().getOrDefault(bp.className, Map.of()).get(bp.methodName + bp.methodDesc);
        Map.Entry<Integer, Integer> floor = lines != null ? lines.floorEntry((int) bp.pc) : null;
        return floor != null ? floor.getValue() : -1;
    }
}
