package com.tonic.plugin.analyses;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.LineSpan;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.MethodSourceInfo;
import com.tonic.service.ClassSources;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The decompiled sources of a project, shared with the editor. */
final class DecompileApiImpl implements AnalysisApi.DecompileApi
{

    private final ProjectModel project;

    DecompileApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public Optional<String> getSource(String className)
    {
        ClassEntryModel cls = project.findClassByName(className);
        return cls != null ? Optional.of(ClassSources.of(cls).getText()) : Optional.empty();
    }

    @Override
    public List<MethodSourceInfo> getMethodSpans(String className)
    {
        ClassEntryModel cls = project.findClassByName(className);
        if (cls == null)
        {
            return Collections.emptyList();
        }
        Map<String, LineSpan> spans = ClassSources.of(cls).getLines().getMethods();
        List<MethodSourceInfo> result = new ArrayList<>(spans.size());
        for (Map.Entry<String, LineSpan> entry : spans.entrySet())
        {
            String key = entry.getKey();
            int paren = key.indexOf('(');
            String name = paren >= 0 ? key.substring(0, paren) : key;
            String desc = paren >= 0 ? key.substring(paren) : "";
            LineSpan span = entry.getValue();
            result.add(new MethodSourceInfo(cls.getClassName(), name, desc, span.getStartLine(), span.getEndLine()));
        }
        return result;
    }

    @Override
    public Optional<MethodSourceInfo> getMethodSpan(String className, String methodName, String descriptor)
    {
        ClassEntryModel cls = project.findClassByName(className);
        if (cls == null)
        {
            return Optional.empty();
        }
        LineSpan span = ClassSources.of(cls).getLines().getMethods().get(methodName + descriptor);
        if (span == null)
        {
            return Optional.empty();
        }
        return Optional.of(new MethodSourceInfo(cls.getClassName(), methodName, descriptor, span.getStartLine(), span.getEndLine()));
    }
}
