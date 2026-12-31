package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.dependency.DependencyAnalyzer;
import com.tonic.yabr.analysis.dependency.DependencyNode;
import java.util.List;
import java.util.stream.Collectors;

/** Tells scripts which classes use which. */
public final class DependencyBridge extends AbstractBridge
{

    private final ProjectModel project;
    private final ProjectReferences references;
    private DependencyAnalyzer analyzer;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public DependencyBridge(ProjectModel project)
    {
        super("dependencies");
        this.project = project;
        this.references = new ProjectReferences(project);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("build", () -> analyzer() != null);
        object.function("classCount", () -> analyzer().size());
        object.function("edgeCount", () -> analyzer().edgeCount());
        object.function("getDependencies", type -> analyzer().getDependencies(name(type)));
        object.function("getDependents", type -> analyzer().getDependents(name(type)));
        object.function("getTransitiveDeps", type -> analyzer().getTransitiveDependencies(name(type)));
        object.function("getTransitiveDependents", type -> analyzer().getTransitiveDependents(name(type)));
        object.function("dependsOn", (user, used) -> analyzer().dependsOn(name(user), name(used)));
        object.function("transitivelyDependsOn", (user, used) -> analyzer().transitivelyDependsOn(name(user), name(used)));
        object.function("findCycles", () -> analyzer().findCircularDependencies());
        object.function("findLeafClasses", () -> analyzer().findLeafClasses());
        object.function("findRootClasses", () -> analyzer().findRootClasses());
        object.function("getClassesInPackage", name -> analyzer().getClassesInPackage(name.asString().replace('.', '/')));
        object.function("getNode", type -> analyzer().getNode(name(type)) == null ? null : wrap(analyzer().getNode(name(type))));
        object.function("getAllNodes", () -> analyzer().getPoolNodes().stream().map(DependencyBridge::wrap).collect(Collectors.toList()));
    }

    private DependencyAnalyzer analyzer()
    {
        if (analyzer == null)
        {
            analyzer = new DependencyAnalyzer(project.getClassPool());
        }
        return analyzer;
    }

    private String name(ScriptValue type)
    {
        return references.classNameOf(type);
    }

    private static ScriptObject wrap(DependencyNode node)
    {
        List<ScriptObject> uses = node.getOutgoingDependencies().stream().map(use -> new ScriptObject().value("from", use.getFromClass()).value("to", use.getToClass()).value("type", use.getType().name())).collect(Collectors.toList());
        return new ScriptObject(node).value("className", node.getClassName()).value("isInPool", node.isInPool()).value("dependencyCount", node.getDependencyCount()).value("dependentCount", node.getDependentCount()).value("outgoingDependencies", uses);
    }
}
