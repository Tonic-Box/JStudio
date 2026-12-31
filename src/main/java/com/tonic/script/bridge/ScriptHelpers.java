package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.service.live.LiveProject;
import com.tonic.yabr.analysis.source.lower.TypeResolver;
import com.tonic.yabr.parser.ClassFile;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import lombok.Getter;

/** Everything JStudio offers to one run of a script, in whichever language it is written. */
@Getter
public final class ScriptHelpers
{

    private final ScriptObject target = new ScriptObject(this);
    private final AnnotationBridge annotations;
    private final ASTBridge ast;
    private final IRBridge ir;
    private final ResultsBridge results;
    private final Map<String, ScriptValue> objects = new LinkedHashMap<>();
    private ClassFile owner;

    /**
     * Makes the helpers.
     *
     * @param project the project the script works on
     * @param live the attached program, or null for none
     * @param console where the helpers write messages
     * @param folder where files with a relative name go, or null for the working directory
     * @param confined whether files may only be written below the folder
     */
    public ScriptHelpers(ProjectModel project, LiveProject live, ScriptConsole console, File folder, boolean confined)
    {
        annotations = new AnnotationBridge(ScriptValue.of(target), console);
        ast = new ASTBridge(ScriptValue.of(target), () -> new TypeResolver(owner == null ? project.getClassPool() : owner.getClassPool(), owner == null ? "java/lang/Object" : owner.getClassName()));
        ir = new IRBridge(ScriptValue.of(target));
        results = new ResultsBridge(console, folder, confined);
        workOn(null, null, null);
        Stream.of(annotations, ast, ir, results, new ProjectBridge(project), new CallGraphBridge(project), new DataFlowBridge(project), new DependencyBridge(project), new StringBridge(project), new PatternBridge(project, console), new TypeBridge(project), new SimulationBridge(project), new PipelineBridge(console)).forEach(this::add);
        objects.put("live", ScriptValue.NULL);
        if (live != null)
        {
            add(new LiveBridge(live));
        }
    }

    private void add(AbstractBridge bridge)
    {
        objects.put(bridge.getName(), bridge.createObject());
    }

    /**
     * Says what is being worked on.
     *
     * @param type the class, or null for none
     * @param methodName the method's name, or null for none
     * @param methodDescriptor the method's descriptor, or null for none
     */
    public void workOn(ClassFile type, String methodName, String methodDescriptor)
    {
        owner = type;
        String className = type == null ? "" : type.getClassName();
        int slash = className.lastIndexOf('/');
        target.value("className", className).value("simpleClassName", className.substring(slash + 1)).value("packageName", slash < 0 ? "" : className.substring(0, slash).replace('/', '.'));
        target.value("methodName", methodName == null ? "" : methodName).value("methodDescriptor", methodDescriptor == null ? "" : methodDescriptor);
    }

    private Stream<AbstractHandlerBridge> handlerBridges()
    {
        return Stream.of(annotations, ast, ir);
    }

    /** @return whether the script asked to be called for code or annotations */
    public boolean hasHandlers()
    {
        return handlerBridges().anyMatch(AbstractHandlerBridge::hasHandlers);
    }

    /** Tells the script that its handlers were called for everything. */
    public void end()
    {
        workOn(null, null, null);
        handlerBridges().forEach(AbstractHandlerBridge::end);
    }

    @Override
    public String toString()
    {
        return "[" + target.get("className") + (target.get("methodName").asString().isEmpty() ? "" : "." + target.get("methodName") + target.get("methodDescriptor")) + "]";
    }
}
