package com.tonic.cli.output;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tonic.util.VisibleText;
import com.tonic.yabr.analysis.query.exec.QueryService;
import com.tonic.yabr.analysis.query.planner.QueryMatch;
import com.tonic.yabr.analysis.query.planner.QueryTarget;

/** Renders what a query found as text, JSON or CSV. */
public final class QueryReport
{

    private static final String CSV_HEADER = "className,methodName,methodDescriptor,offset,detail\n";

    private QueryReport()
    {
    }

    /**
     * Renders the matches of a query and the places in the bytecode that made them match.
     *
     * @param format the format
     * @param result what the query found
     * @return the report; in JSON one object, in CSV a row for each place or for a match without one
     */
    public static String of(OutputFormat format, QueryService.QueryResult result)
    {
        switch (format)
        {
            case JSON:
                return JsonText.of(json(result));
            case CSV:
                return csv(result);
            default:
                return text(result);
        }
    }

    private static String text(QueryService.QueryResult result)
    {
        StringBuilder text = new StringBuilder();
        for (QueryMatch match : result.results())
        {
            text.append(VisibleText.of(nameOf(match.getTarget()))).append('\n');
            for (QueryMatch place : match.getEvidence())
            {
                text.append("  @").append(offsetOf(place)).append(' ').append(VisibleText.of(detailOf(place))).append('\n');
            }
        }
        return text.toString();
    }

    private static JsonObject json(QueryService.QueryResult result)
    {
        JsonArray matches = new JsonArray();
        for (QueryMatch match : result.results())
        {
            JsonObject json = new JsonObject();
            json.addProperty("className", classOf(match.getTarget()));
            if (match.getTarget() instanceof QueryTarget.MethodTarget)
            {
                QueryTarget.MethodTarget method = (QueryTarget.MethodTarget) match.getTarget();
                json.addProperty("methodName", method.methodName());
                json.addProperty("methodDescriptor", method.descriptor());
            }
            JsonArray places = new JsonArray();
            for (QueryMatch place : match.getEvidence())
            {
                JsonObject found = new JsonObject();
                found.addProperty("offset", offsetOf(place));
                found.addProperty("detail", detailOf(place));
                places.add(found);
            }
            json.add("places", places);
            matches.add(json);
        }

        JsonObject json = new JsonObject();
        json.addProperty("complete", result.completed());
        json.addProperty("unreadableMethods", result.unreadable().size());
        json.addProperty("matchCount", result.resultCount());
        json.add("matches", matches);
        return json;
    }

    private static String csv(QueryService.QueryResult result)
    {
        StringBuilder rows = new StringBuilder(CSV_HEADER);
        for (QueryMatch match : result.results())
        {
            QueryTarget.MethodTarget method = match.getTarget() instanceof QueryTarget.MethodTarget ? (QueryTarget.MethodTarget) match.getTarget() : null;
            String className = classOf(match.getTarget());
            String methodName = method == null ? null : method.methodName();
            String descriptor = method == null ? null : method.descriptor();
            if (match.getEvidence().isEmpty())
            {
                rows.append(CsvText.row(className, methodName, descriptor, null, null));
            }
            match.getEvidence().forEach(place -> rows.append(CsvText.row(className, methodName, descriptor, offsetOf(place), detailOf(place))));
        }
        return rows.toString();
    }

    private static String classOf(QueryTarget target)
    {
        return target instanceof QueryTarget.MethodTarget ? ((QueryTarget.MethodTarget) target).className() : ((QueryTarget.ClassTarget) target).className();
    }

    private static String nameOf(QueryTarget target)
    {
        return target instanceof QueryTarget.MethodTarget ? ((QueryTarget.MethodTarget) target).getSignature() : classOf(target);
    }

    private static int offsetOf(QueryMatch place)
    {
        return ((QueryTarget.PCTarget) place.getTarget()).pc();
    }

    private static String detailOf(QueryMatch place)
    {
        return String.valueOf(place.getAttribute("detail"));
    }
}
