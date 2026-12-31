package com.tonic.plugin.analyses;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import lombok.Getter;

/** The AnalysisApi over one project model. */
@Getter
public final class AnalysisApiImpl implements AnalysisApi
{

    private final CallGraphApi callGraph;
    private final DataFlowApi dataFlow;
    private final PatternApi patterns;
    private final TypeApi types;
    private final StringApi strings;
    private final DecompileApi decompile;
    private final XrefApi xrefs;
    private final QueryApi query;
    private final DeadCodeApi deadCode;

    /**
     * Creates the API over a project.
     *
     * @param project the project to analyse
     */
    public AnalysisApiImpl(ProjectModel project)
    {
        callGraph = new CallGraphApiImpl(project);
        dataFlow = new DataFlowApiImpl(project);
        strings = new StringApiImpl(project);
        patterns = new PatternApiImpl(project, strings);
        types = new TypeApiImpl(project);
        decompile = new DecompileApiImpl(project);
        xrefs = new XrefApiImpl(project);
        query = new QueryApiImpl(project);
        deadCode = new DeadCodeApiImpl(project);
    }
}
