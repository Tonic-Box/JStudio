package com.tonic.plugin.analyses;

import com.tonic.event.events.FindUsagesEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.UsageInfo;
import com.tonic.service.XrefQueryService;
import com.tonic.yabr.analysis.xref.Xref;

import java.util.ArrayList;
import java.util.List;

/** Usage searches in the cross-references of a project. */
final class XrefApiImpl implements AnalysisApi.XrefApi
{

    private final ProjectModel project;

    XrefApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public void ensureBuilt()
    {
        project.xrefDatabase();
    }

    @Override
    public List<UsageInfo> findUsages(TargetKind kind, String className, String memberName, String descriptor)
    {
        FindUsagesEvent.TargetType type;
        switch (kind)
        {
            case METHOD:
                type = FindUsagesEvent.TargetType.METHOD;
                break;
            case FIELD:
                type = FindUsagesEvent.TargetType.FIELD;
                break;
            default:
                type = FindUsagesEvent.TargetType.CLASS;
                memberName = null;
                descriptor = null;
                break;
        }
        ClassEntryModel cls = project.findClassByName(className);
        String internal = cls != null ? cls.getClassName() : className.replace('.', '/');
        List<Xref> all = XrefQueryService.getUsages(project, project.xrefDatabase(), type, internal, memberName, descriptor);
        List<UsageInfo> result = new ArrayList<>(all.size());
        for (Xref xref : all)
        {
            result.add(new UsageInfo(xref.getSourceClass(), xref.getSourceMethod(), xref.getSourceMethodDesc(), xref.getType().name(), xref.getTargetMember()));
        }
        return result;
    }
}
