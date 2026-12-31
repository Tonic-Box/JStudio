package com.tonic.plugin.analyses;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.QueryResult;
import com.tonic.util.Failures;
import com.tonic.yabr.analysis.query.exec.QueryBatchRunner;
import com.tonic.yabr.analysis.query.exec.QueryService;
import com.tonic.yabr.analysis.query.planner.QueryMatch;
import com.tonic.yabr.analysis.query.planner.QueryTarget;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/** Runs bytecode queries over a project. */
final class QueryApiImpl implements AnalysisApi.QueryApi
{

    private final ProjectModel project;

    QueryApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public QueryResult run(String dsl, long timeBudgetMs, int limit)
    {
        QueryService service = new QueryService(project.getClassPool());
        service.setUserClassNames(project.getUserClassNames());
        QueryService.QueryConfig config = QueryService.QueryConfig.builder().timeBudgetMs(timeBudgetMs).build();
        try
        {
            var result = service.executeAsync(dsl, config, NOOP_PROGRESS).get();
            if (result.hasError())
            {
                return new QueryResult(true, result.error(), Collections.emptyList(), 0, 0L, false);
            }
            List<QueryMatch> matches = result.results();
            List<String> labels = matches.stream().limit(limit).map(QueryApiImpl::matchLabel).collect(Collectors.toList());
            return new QueryResult(false, null, labels, result.resultCount(), result.executionTimeMs(), matches.size() > limit);
        }
        catch (Exception e)
        {
            return new QueryResult(true, Failures.describe(e), Collections.emptyList(), 0, 0L, false);
        }
        finally
        {
            service.shutdown();
        }
    }

    private static String matchLabel(QueryMatch match)
    {
        QueryTarget target = match.getTarget();
        if (target instanceof QueryTarget.MethodTarget)
        {
            return ((QueryTarget.MethodTarget) target).getSignature();
        }
        if (target instanceof QueryTarget.PCTarget)
        {
            return ((QueryTarget.PCTarget) target).getSignature();
        }
        if (target instanceof QueryTarget.ClassTarget)
        {
            return ((QueryTarget.ClassTarget) target).className();
        }
        Object cls = match.getAttribute("class");
        return cls != null ? cls.toString() : "(match)";
    }

    private static final QueryBatchRunner.ProgressListener NOOP_PROGRESS = new QueryBatchRunner.ProgressListener()
    {
        @Override
        public void onPhaseStart(String phase, int total)
        {
        }

        @Override
        public void onProgress(int current, int total, String message)
        {
        }

        @Override
        public void onComplete(int matchCount)
        {
        }
    };
}
