package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.NamePatterns;
import com.tonic.yabr.analysis.pattern.PatternSearch;
import com.tonic.yabr.analysis.pattern.SearchResult;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewInstruction;
import com.tonic.yabr.analysis.ssa.ir.TypeCheckInstruction;
import com.tonic.yabr.analysis.ssa.type.IRType;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Lets scripts search the code of all classes. Names may contain stars. */
public final class PatternBridge extends AbstractBridge
{

    private static final int DEFAULT_LIMIT = 1000;

    private final ProjectModel project;
    private final ScriptConsole console;
    private int limit = DEFAULT_LIMIT;

    /**
     * Creates the bridge.
     *
     * @param project the project
     * @param console where it says that a search stopped at the limit
     */
    public PatternBridge(ProjectModel project, ScriptConsole console)
    {
        super("patterns");
        this.project = project;
        this.console = console;
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("setLimit", count ->
        {
            limit = Math.max(1, count.asInt());
            return null;
        });
        object.function("findMethodCalls", name -> wrapAll(find("method", textOf(name))));
        object.function("findFieldAccesses", name -> wrapAll(find("field", textOf(name))));
        object.function("findAllocations", type -> wrapAll(find("new", textOf(type))));
        object.function("findCasts", type -> wrapAll(find("cast", textOf(type))));
        object.function("findInstanceOf", type -> wrapAll(find("instanceof", textOf(type))));
        object.function("findNullChecks", () -> wrapAll(find("null", "")));
        object.function("findThrows", () -> wrapAll(find("throw", "")));
        object.function("findAll", wanted -> wrapAll(find(wanted)));
        object.function("count", wanted -> find(wanted).size());
    }

    private static String textOf(ScriptValue value)
    {
        return value.isNull() ? "" : value.asString();
    }

    private List<SearchResult> find(ScriptValue wanted)
    {
        ScriptObject options = wanted.asObject();
        return find(options.has("type") ? options.get("type").asString() : "method", textOf(options.get("pattern")));
    }

    private List<SearchResult> find(String kind, String pattern)
    {
        List<SearchResult> found = search(kind, pattern);
        if (found.size() >= limit)
        {
            console.warn("The search stopped at " + limit + " results. patterns.setLimit allows more");
        }
        return found;
    }

    private List<SearchResult> search(String kind, String pattern)
    {
        PatternSearch search = new PatternSearch(project.getClassPool()).inAllClasses().limit(limit);
        switch (kind.toLowerCase())
        {
            case "method":
            case "methodcall":
                Predicate<String[]> called = member(pattern, true);
                return find(search, InvokeInstruction.class, call -> called.test(new String[]{call.getOwner(), call.getName()}));
            case "field":
                Predicate<String[]> accessed = member(pattern, false);
                return find(search, FieldAccessInstruction.class, access -> accessed.test(new String[]{access.getOwner(), access.getName()}));
            case "new":
            case "allocation":
                Predicate<String> made = type(pattern);
                return find(search, NewInstruction.class, allocation -> made.test(allocation.getClassName()));
            case "cast":
                Predicate<String> cast = type(pattern);
                return find(search, TypeCheckInstruction.class, check -> check.isCast() && cast.test(nameOf(check.getTargetType())));
            case "instanceof":
                Predicate<String> tested = type(pattern);
                return find(search, TypeCheckInstruction.class, check -> check.isInstanceOf() && tested.test(nameOf(check.getTargetType())));
            case "null":
                return search.findNullChecks();
            case "throw":
                return search.findThrows();
            default:
                throw new ScriptException("Cannot search for '" + kind + "', only for method, field, new, cast, instanceof, null and throw");
        }
    }

    private static <T extends IRInstruction> List<SearchResult> find(PatternSearch search, Class<T> kind, Predicate<T> wanted)
    {
        return search.findPattern((instruction, body, method, owner) -> kind.isInstance(instruction) && wanted.test(kind.cast(instruction)));
    }

    private static Predicate<String[]> member(String pattern, boolean loneNameIsOwner)
    {
        int dot = pattern.lastIndexOf('.');
        String ownerPattern = dot >= 0 ? pattern.substring(0, dot) : loneNameIsOwner ? pattern : "";
        String namePattern = dot >= 0 ? pattern.substring(dot + 1) : loneNameIsOwner ? "" : pattern;
        Predicate<String> owner = type(ownerPattern);
        Pattern name = NamePatterns.forMembers(namePattern.isEmpty() ? "*" : namePattern);
        return found -> name.matcher(found[1]).matches() && owner.test(found[0]);
    }

    private static Predicate<String> type(String pattern)
    {
        if (pattern.isEmpty())
        {
            return name -> true;
        }
        Pattern wanted = NamePatterns.forClasses(pattern);
        return name -> wanted.matcher(name).matches() || wanted.matcher(name.substring(name.lastIndexOf('/') + 1)).matches();
    }

    private static String nameOf(IRType type)
    {
        String descriptor = type.getDescriptor();
        return descriptor.startsWith("L") ? descriptor.substring(1, descriptor.length() - 1) : descriptor;
    }

    private static List<ScriptObject> wrapAll(List<SearchResult> found)
    {
        return found.stream().map(result -> new ScriptObject().value("className", result.getClassName()).value("methodName", result.getMethodName()).value("methodDesc", result.getMethodDescriptor()).value("description", result.getDescription())).collect(Collectors.toList());
    }
}
