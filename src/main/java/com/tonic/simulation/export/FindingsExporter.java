package com.tonic.simulation.export;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.tonic.simulation.model.SimulationFinding;
import com.tonic.util.DescriptorParser;
import com.tonic.util.Html;

import java.util.List;
import java.util.Locale;

/** Exports simulation findings as JSON or HTML reports. */
public final class FindingsExporter
{

    private FindingsExporter()
    {
    }

    /**
     * Renders the findings as JSON with a per-severity summary.
     *
     * @param findings the findings to render
     * @return the JSON text
     */
    public static String toJson(List<SimulationFinding> findings)
    {
        JsonArray all = new JsonArray();
        for (SimulationFinding finding : findings)
        {
            JsonObject one = new JsonObject();
            one.addProperty("type", finding.getType().name());
            one.addProperty("severity", finding.getSeverity().name());
            one.addProperty("class", finding.getClassName());
            one.addProperty("method", finding.getMethodName());
            one.addProperty("methodDesc", finding.getMethodDesc());
            one.addProperty("title", finding.getTitle());
            one.addProperty("description", finding.getDescription());
            one.addProperty("recommendation", finding.getRecommendation());
            one.addProperty("bytecodeOffset", finding.getBytecodeOffset());
            all.add(one);
        }

        JsonObject summary = new JsonObject();
        summary.addProperty("totalFindings", findings.size());
        for (SimulationFinding.Severity severity : SimulationFinding.Severity.values())
        {
            summary.addProperty(severity.name().toLowerCase(Locale.ROOT) + "Count", countBySeverity(findings, severity));
        }

        JsonObject report = new JsonObject();
        report.add("findings", all);
        report.add("summary", summary);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().serializeNulls().create().toJson(report);
    }

    private static int countBySeverity(List<SimulationFinding> findings, SimulationFinding.Severity severity)
    {
        return (int) findings.stream()
                .filter(f -> f.getSeverity() == severity)
                .count();
    }

    /**
     * Renders the findings as an HTML page with a per-severity summary.
     *
     * @param findings the findings to render
     * @return the page
     */
    public static String toHtml(List<SimulationFinding> findings)
    {
        StringBuilder page = new StringBuilder();
        page.append("<!DOCTYPE html>\n");
        page.append("<html>\n<head>\n");
        page.append("<meta charset=\"UTF-8\">\n");
        page.append("<title>Simulation Analysis Report</title>\n");
        page.append("<style>\n");
        page.append("body { font-family: sans-serif; margin: 20px; background: #1e1e1e; color: #d4d4d4; }\n");
        page.append("h1 { color: #569cd6; }\n");
        page.append("table { border-collapse: collapse; width: 100%; margin-top: 20px; }\n");
        page.append("th, td { border: 1px solid #3c3c3c; padding: 8px; text-align: left; }\n");
        page.append("th { background: #252526; color: #569cd6; }\n");
        page.append("tr:nth-child(even) { background: #2d2d2d; }\n");
        page.append(".severity-critical { color: #f14c4c; font-weight: bold; }\n");
        page.append(".severity-high { color: #f14c4c; }\n");
        page.append(".severity-medium { color: #cca700; }\n");
        page.append(".severity-low { color: #89d185; }\n");
        page.append(".severity-info { color: #6a9955; }\n");
        page.append(".summary { background: #252526; padding: 15px; margin: 20px 0; border-radius: 5px; }\n");
        page.append("</style>\n");
        page.append("</head>\n<body>\n");
        page.append("<h1>Simulation Analysis Report</h1>\n");

        page.append("<div class=\"summary\">\n");
        page.append("<h2>Summary</h2>\n");
        page.append("<p>Total Findings: ").append(findings.size()).append("</p>\n");
        page.append("<p>Critical: ").append(countBySeverity(findings, SimulationFinding.Severity.CRITICAL)).append("</p>\n");
        page.append("<p>High: ").append(countBySeverity(findings, SimulationFinding.Severity.HIGH)).append("</p>\n");
        page.append("<p>Medium: ").append(countBySeverity(findings, SimulationFinding.Severity.MEDIUM)).append("</p>\n");
        page.append("<p>Low: ").append(countBySeverity(findings, SimulationFinding.Severity.LOW)).append("</p>\n");
        page.append("<p>Info: ").append(countBySeverity(findings, SimulationFinding.Severity.INFO)).append("</p>\n");
        page.append("</div>\n");

        page.append("<table>\n");
        page.append("<tr><th>Type</th><th>Severity</th><th>Class</th><th>Method</th><th>Title</th></tr>\n");

        for (SimulationFinding finding : findings)
        {
            String severityClass = "severity-" + finding.getSeverity().name().toLowerCase(Locale.ROOT);
            page.append("<tr>\n");
            page.append("<td>").append(Html.escape(finding.getType().name())).append("</td>\n");
            page.append("<td class=\"").append(severityClass).append("\">").append(finding.getSeverity().name()).append("</td>\n");
            page.append("<td>").append(Html.escape(DescriptorParser.extractSimpleName(finding.getClassName()))).append("</td>\n");
            page.append("<td>").append(Html.escape(finding.getMethodName())).append("</td>\n");
            page.append("<td>").append(Html.escape(finding.getTitle())).append("</td>\n");
            page.append("</tr>\n");
        }

        page.append("</table>\n");
        page.append("</body>\n</html>\n");
        return page.toString();
    }
}
