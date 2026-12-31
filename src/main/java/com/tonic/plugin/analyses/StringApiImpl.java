package com.tonic.plugin.analyses;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.StringInfo;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.Item;
import com.tonic.yabr.parser.constpool.StringRefItem;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** The string constants of a project. */
final class StringApiImpl implements AnalysisApi.StringApi
{

    private static final int UNKNOWN_LINE = -1;

    private final ProjectModel project;

    StringApiImpl(ProjectModel project)
    {
        this.project = project;
    }

    @Override
    public List<StringInfo> getAllStrings()
    {
        List<StringInfo> strings = new ArrayList<>();
        for (ClassEntryModel entry : project.getAllClasses())
        {
            ConstPool constants = entry.getClassFile().getConstPool();
            for (Item<?> constant : constants.getItems())
            {
                if (constant instanceof StringRefItem)
                {
                    String value = constants.getUtf8(((StringRefItem) constant).getValue());
                    if (!value.isEmpty())
                    {
                        strings.add(new StringInfo(value, entry.getClassName(), "", UNKNOWN_LINE));
                    }
                }
            }
        }
        return strings;
    }

    @Override
    public List<StringInfo> findStrings(String pattern)
    {
        Pattern regex = Pattern.compile(pattern);
        return getAllStrings().stream().filter(string -> regex.matcher(string.getValue()).find()).collect(Collectors.toList());
    }

    @Override
    public Map<String, List<StringInfo>> getStringsByClass()
    {
        return getAllStrings().stream().collect(Collectors.groupingBy(StringInfo::getClassName));
    }

    @Override
    public List<StringInfo> getPotentialSecrets()
    {
        return findStrings("(?i)(password|secret|key|token|api[_-]?key|auth)");
    }

    @Override
    public List<StringInfo> getUrls()
    {
        return findStrings("(?i)https?://[^\\s\"']+");
    }

    @Override
    public List<StringInfo> getSqlQueries()
    {
        return findStrings("(?i)(SELECT|INSERT|UPDATE|DELETE|CREATE|DROP|ALTER)\\s+");
    }
}
