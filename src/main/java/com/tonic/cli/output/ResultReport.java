package com.tonic.cli.output;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tonic.cli.engine.ExecutionResult;
import com.tonic.plugin.result.Finding;
import com.tonic.plugin.result.Location;

import java.util.List;
import java.util.stream.Collectors;

/** Renders the outcome of headless runs as text, JSON or CSV. */
public final class ResultReport
{

    private static final String CSV_HEADER = "severity,category,message,className,methodName,lineNumber,target\n";

    private ResultReport()
    {
    }

    /**
     * Renders one run.
     *
     * @param format the format
     * @param result the outcome
     * @return the report; in JSON one object
     */
    public static String of(OutputFormat format, ExecutionResult result)
    {
        return format == OutputFormat.JSON ? JsonText.of(json(result)) : ofAll(format, List.of(result));
    }

    /**
     * Renders several runs as one report.
     *
     * @param format the format
     * @param results the outcomes
     * @return the report; in JSON an array, in CSV one table
     */
    public static String ofAll(OutputFormat format, List<ExecutionResult> results)
    {
        switch (format)
        {
            case JSON:
                JsonArray all = new JsonArray();
                results.forEach(result -> all.add(json(result)));
                return JsonText.of(all);
            case CSV:
                return CSV_HEADER + results.stream().map(ResultReport::csv).collect(Collectors.joining());
            default:
                return results.stream().map(ResultReport::text).collect(Collectors.joining("\n"));
        }
    }

    private static String text(ExecutionResult result)
    {
        StringBuilder text = new StringBuilder("=== " + result.getTarget() + " ===\n");
        text.append("Status: ").append(result.isSuccess() ? "SUCCESS" : "FAILED").append('\n');
        text.append("Duration: ").append(result.getDurationMs()).append("ms\n");
        text.append("Classes: ").append(result.getClassCount()).append('\n');
        text.append("Methods: ").append(result.getMethodCount()).append('\n');
        if (!result.getFindings().isEmpty())
        {
            text.append("\n=== Findings (").append(result.getFindings().size()).append(") ===\n");
        }
        for (Finding finding : result.getFindings())
        {
            text.append("\n[").append(finding.getSeverity()).append("] ").append(finding.getCategory());
            text.append(isPresent(finding.getTitle()) ? ": " + finding.getTitle() : "").append('\n');
            text.append(isPresent(finding.getMessage()) ? "  " + finding.getMessage() + "\n" : "");
            text.append(finding.getLocation() != null ? "  Location: " + finding.getLocation() + "\n" : "");
        }
        if (!result.getSummary().isEmpty())
        {
            text.append("\n=== Summary ===\n").append(result.getSummary()).append('\n');
        }
        if (!result.isSuccess())
        {
            text.append("\nError: ").append(result.getErrorMessage()).append('\n');
        }
        return text.toString();
    }

    private static JsonObject json(ExecutionResult result)
    {
        JsonObject json = new JsonObject();
        json.addProperty("target", result.getTarget().toString());
        json.addProperty("success", result.isSuccess());
        if (!result.isSuccess())
        {
            json.addProperty("error", result.getErrorMessage());
        }
        json.addProperty("durationMs", result.getDurationMs());
        json.addProperty("classesProcessed", result.getClassCount());
        json.addProperty("methodsProcessed", result.getMethodCount());
        json.addProperty("summary", result.getSummary());
        json.addProperty("findingsCount", result.getFindings().size());
        JsonArray findings = new JsonArray();
        result.getFindings().forEach(finding -> findings.add(json(finding)));
        json.add("findings", findings);
        return json;
    }

    private static JsonObject json(Finding finding)
    {
        JsonObject json = new JsonObject();
        json.addProperty("plugin", finding.getPluginId());
        json.addProperty("severity", finding.getSeverity().name());
        json.addProperty("category", finding.getCategory());
        json.addProperty("title", finding.getTitle());
        json.addProperty("message", finding.getMessage());
        Location location = finding.getLocation();
        if (location != null)
        {
            json.addProperty("location", location.toString());
            json.addProperty("className", location.getClassName());
            json.addProperty("methodName", location.getMethodName());
            json.addProperty("methodDescriptor", location.getMethodDescriptor());
            json.addProperty("fieldName", location.getFieldName());
            json.addProperty("lineNumber", location.getLineNumber());
        }
        return json;
    }

    private static String csv(ExecutionResult result)
    {
        StringBuilder rows = new StringBuilder();
        for (Finding finding : result.getFindings())
        {
            Location location = finding.getLocation();
            rows.append(CsvText.row(finding.getSeverity(), finding.getCategory(), finding.getMessage(), location != null ? location.getClassName() : null, location != null ? location.getMethodName() : null, location != null ? location.getLineNumber() : null, result.getTarget()));
        }
        return rows.toString();
    }

    private static boolean isPresent(String text)
    {
        return text != null && !text.isEmpty();
    }
}
