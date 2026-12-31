package com.tonic.plugin.analyses;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.DeadCodeResult;
import com.tonic.plugin.api.AnalysisApi.DeadItemInfo;
import com.tonic.service.deadcode.DeadCodeAnalyzer;
import com.tonic.service.deadcode.DeadCodeConfig;
import com.tonic.service.deadcode.DeadCodeReport;
import com.tonic.service.deadcode.DeadItem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The dead-code analysis of a project. */
final class DeadCodeApiImpl implements AnalysisApi.DeadCodeApi
{

    private final ProjectModel project;

    DeadCodeApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public DeadCodeResult analyze(boolean publicAsEntryPoints)
    {
        DeadCodeConfig config = new DeadCodeConfig(publicAsEntryPoints, Collections.emptySet(), Collections.emptySet());
        DeadCodeReport report = new DeadCodeAnalyzer(project, config).analyze();
        return new DeadCodeResult(mapDead(report.getDeadClasses()), mapDead(report.getDeadMethods()), mapDead(report.getDeadFields()));
    }

    private List<DeadItemInfo> mapDead(List<DeadItem> items)
    {
        List<DeadItemInfo> out = new ArrayList<>(items.size());
        for (DeadItem item : items)
        {
            out.add(new DeadItemInfo(item.getOwner(), item.displayLabel()));
        }
        return out;
    }
}
