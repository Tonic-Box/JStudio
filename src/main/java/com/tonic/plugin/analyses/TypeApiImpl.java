package com.tonic.plugin.analyses;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The type hierarchy of a project. */
final class TypeApiImpl implements AnalysisApi.TypeApi
{

    private final ProjectModel project;

    TypeApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public boolean isSubtypeOf(String type, String supertype)
    {
        String target = supertype.replace('.', '/');
        return type.replace('.', '/').equals(target) || getSupertypes(type).contains(target);
    }

    @Override
    public List<String> getSubtypes(String type)
    {
        Map<String, List<String>> direct = new HashMap<>();
        for (ClassEntryModel entry : project.getAllClasses())
        {
            if (entry.getSuperClassName() != null)
            {
                direct.computeIfAbsent(entry.getSuperClassName(), k -> new ArrayList<>()).add(entry.getClassName());
            }
            for (String iface : entry.getInterfaceNames())
            {
                direct.computeIfAbsent(iface, k -> new ArrayList<>()).add(entry.getClassName());
            }
        }
        Set<String> seen = new LinkedHashSet<>();
        Deque<String> pending = new ArrayDeque<>();
        pending.add(type.replace('.', '/'));
        while (!pending.isEmpty())
        {
            for (String sub : direct.getOrDefault(pending.poll(), Collections.emptyList()))
            {
                if (seen.add(sub))
                {
                    pending.add(sub);
                }
            }
        }
        return new ArrayList<>(seen);
    }

    @Override
    public List<String> getSupertypes(String type)
    {
        Set<String> seen = new LinkedHashSet<>();
        ClassEntryModel start = project.findClassByName(type);
        if (start == null)
        {
            return new ArrayList<>();
        }
        Deque<ClassEntryModel> pending = new ArrayDeque<>();
        pending.add(start);
        while (!pending.isEmpty())
        {
            ClassEntryModel entry = pending.poll();
            List<String> direct = new ArrayList<>();
            if (entry.getSuperClassName() != null)
            {
                direct.add(entry.getSuperClassName());
            }
            direct.addAll(entry.getInterfaceNames());
            for (String parent : direct)
            {
                if (seen.add(parent))
                {
                    ClassEntryModel parentEntry = project.findClassByName(parent);
                    if (parentEntry != null)
                    {
                        pending.add(parentEntry);
                    }
                }
            }
        }
        return new ArrayList<>(seen);
    }

    @Override
    public String getCommonSupertype(String type1, String type2)
    {
        List<String> second = withSupertypes(type2);
        return withSupertypes(type1).stream().filter(second::contains).findFirst().orElse("java/lang/Object");
    }

    private List<String> withSupertypes(String type)
    {
        List<String> types = getSupertypes(type);
        types.add(0, type.replace('.', '/'));
        return types;
    }
}
