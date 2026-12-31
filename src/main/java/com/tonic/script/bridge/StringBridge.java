package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.plugin.analyses.AnalysisApiImpl;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.StringInfo;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import java.util.stream.Collectors;

/** Gives scripts the texts in the project's classes. */
public final class StringBridge extends AbstractBridge
{

    private static final String PATHS = "[A-Za-z]:\\\\[^\"<>|\\n]+|/[\\w./\\-]{3,}";

    private final AnalysisApi.StringApi strings;
    private final ProjectReferences references;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public StringBridge(ProjectModel project)
    {
        super("strings");
        this.strings = new AnalysisApiImpl(project).getStrings();
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("count", () -> strings.getAllStrings().size());
        object.function("getAll", () -> wrapAll(strings.getAllStrings()));
        object.function("find", text -> wrapAll(strings.findStrings("(?i)" + Pattern.quote(text.asString()))));
        object.function("findRegex", this::findRegex);
        object.function("findUrls", () -> wrapAll(strings.getUrls()));
        object.function("findPaths", () -> wrapAll(strings.findStrings(PATHS)));
        object.function("findSql", () -> wrapAll(strings.getSqlQueries()));
        object.function("findSecrets", () -> wrapAll(strings.getPotentialSecrets()));
        object.function("inClass", type -> wrapAll(strings.getStringsByClass().getOrDefault(references.classNameOf(type), List.of())));
        object.function("groupByClass", () -> strings.getStringsByClass().entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry -> valuesOf(entry.getValue()))));
        object.function("unique", () -> valuesOf(strings.getAllStrings()).stream().distinct().collect(Collectors.toList()));
    }

    private List<ScriptObject> findRegex(ScriptValue pattern)
    {
        try
        {
            return wrapAll(strings.findStrings(pattern.asString()));
        }
        catch (PatternSyntaxException e)
        {
            throw new ScriptException("The pattern is wrong: " + e.getMessage());
        }
    }

    private static List<String> valuesOf(List<StringInfo> found)
    {
        return found.stream().map(StringInfo::getValue).collect(Collectors.toList());
    }

    private static List<ScriptObject> wrapAll(List<StringInfo> found)
    {
        return found.stream().map(string -> new ScriptObject().value("value", string.getValue()).value("className", string.getClassName()).value("length", string.getValue().length())).collect(Collectors.toList());
    }
}
