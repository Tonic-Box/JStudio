package com.tonic.plugin.analyses;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.AnalysisApi;
import com.tonic.plugin.api.AnalysisApi.PatternMatch;
import com.tonic.plugin.api.AnalysisApi.PatternMatcher;
import com.tonic.plugin.context.ProjectApiImpl;
import com.tonic.util.NamePatterns;
import com.tonic.yabr.analysis.pattern.PatternSearch;
import com.tonic.yabr.analysis.pattern.SearchResult;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.RuntimeVisibleParameterAnnotationsAttribute;
import com.tonic.yabr.parser.attribute.annotation.Annotation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Searches for calls, field accesses, strings, annotations and what plugins register, over a project. */
final class PatternApiImpl implements AnalysisApi.PatternApi
{

    private static final int UNKNOWN_LINE = -1;

    private final ProjectModel project;
    private final AnalysisApi.StringApi strings;
    private final Map<String, PatternMatcher> customPatterns = new ConcurrentHashMap<>();

    PatternApiImpl(ProjectModel project, AnalysisApi.StringApi strings)
    {
        this.project = project;
        this.strings = strings;
    }

    @Override
    public void registerCustomPattern(String name, PatternMatcher matcher)
    {
        customPatterns.put(name, matcher);
    }

    @Override
    public List<PatternMatch> findPattern(String patternType)
    {
        PatternMatcher matcher = customPatterns.get(patternType);
        if (matcher == null)
        {
            throw new IllegalArgumentException("No pattern is registered under the name " + patternType);
        }
        return new ProjectApiImpl(project).getClasses().stream().flatMap(type -> matcher.match(type).stream()).collect(Collectors.toList());
    }

    @Override
    public List<PatternMatch> findMethodCalls(String ownerPattern, String namePattern)
    {
        Pattern owner = NamePatterns.forClasses(ownerPattern);
        Pattern name = NamePatterns.forMembers(namePattern);
        return search(InvokeInstruction.class, call -> owner.matcher(call.getOwner()).matches() && name.matcher(call.getName()).matches());
    }

    @Override
    public List<PatternMatch> findFieldAccess(String ownerPattern, String namePattern)
    {
        Pattern owner = NamePatterns.forClasses(ownerPattern);
        Pattern name = NamePatterns.forMembers(namePattern);
        return search(FieldAccessInstruction.class, access -> owner.matcher(access.getOwner()).matches() && name.matcher(access.getName()).matches());
    }

    private <T extends IRInstruction> List<PatternMatch> search(Class<T> kind, Predicate<T> wanted)
    {
        PatternSearch search = new PatternSearch(project.getClassPool()).inAllClasses().limit(Integer.MAX_VALUE);
        return search.findPattern((instruction, body, method, owner) -> kind.isInstance(instruction) && wanted.test(kind.cast(instruction))).stream().map(PatternApiImpl::match).collect(Collectors.toList());
    }

    private static PatternMatch match(SearchResult found)
    {
        return new PatternMatch(found.getClassFile().getClassName(), found.getMethod().getName(), found.getInstruction().getLine(), found.getDescription(), Map.of("descriptor", found.getMethod().getDesc()));
    }

    @Override
    public List<PatternMatch> findStringLiterals(String pattern)
    {
        return strings.findStrings(pattern).stream().map(found -> new PatternMatch(found.getClassName(), found.getMethodName(), found.getLineNumber(), found.getValue(), Map.of())).collect(Collectors.toList());
    }

    @Override
    public List<PatternMatch> findAnnotations(String annotationType)
    {
        Pattern type = NamePatterns.forClasses(annotationType);
        List<PatternMatch> matches = new ArrayList<>();
        for (ClassEntryModel entry : project.getAllClasses())
        {
            ClassFile owner = entry.getClassFile();
            String className = entry.getClassName();
            typesIn(owner.getClassAttributes(), type).forEach(found -> matches.add(new PatternMatch(className, "", UNKNOWN_LINE, found, Map.of("target", "class"))));
            for (FieldEntry field : owner.getFields())
            {
                typesIn(field.getAttributes(), type).forEach(found -> matches.add(new PatternMatch(className, "", UNKNOWN_LINE, found, Map.of("target", "field", "field", field.getName(), "descriptor", field.getDesc()))));
            }
            for (MethodEntry method : owner.getMethods())
            {
                typesIn(method.getAttributes(), type).forEach(found -> matches.add(new PatternMatch(className, method.getName(), UNKNOWN_LINE, found, Map.of("target", "method", "descriptor", method.getDesc()))));
                parameterTypesIn(method.getAttributes(), type).forEach(found -> matches.add(new PatternMatch(className, method.getName(), UNKNOWN_LINE, found, Map.of("target", "parameter", "descriptor", method.getDesc()))));
            }
        }
        return matches;
    }

    private static List<String> typesIn(List<Attribute> attributes, Pattern type)
    {
        return names(attributes.stream().filter(RuntimeVisibleAnnotationsAttribute.class::isInstance).flatMap(attribute -> ((RuntimeVisibleAnnotationsAttribute) attribute).getAnnotations().stream()), type);
    }

    private static List<String> parameterTypesIn(List<Attribute> attributes, Pattern type)
    {
        return names(attributes.stream().filter(RuntimeVisibleParameterAnnotationsAttribute.class::isInstance).flatMap(attribute -> ((RuntimeVisibleParameterAnnotationsAttribute) attribute).getParameterAnnotations().stream()).flatMap(List::stream), type);
    }

    private static List<String> names(Stream<Annotation> annotations, Pattern type)
    {
        return annotations.map(Annotation::getTypeDescriptor).map(descriptor -> descriptor.substring(1, descriptor.length() - 1)).filter(name -> type.matcher(name).matches()).collect(Collectors.toList());
    }
}
