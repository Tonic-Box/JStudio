package com.tonic.ui.navigator;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.ui.util.JdkClassFilter;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The nodes for a project's packages, classes and resources, or for those of them that have a text in their name. */
final class ProjectTree
{

    private static final String DEFAULT_PACKAGE = "(default package)";

    @Getter
    private final NavigatorNode root;
    private final Map<String, NavigatorNode> nodes = new HashMap<>();
    private final String filter;

    private ProjectTree(NavigatorNode root, String filter)
    {
        this.root = root;
        this.filter = filter;
    }

    /**
     * Makes the nodes. The members of a class are only added once they are looked at.
     *
     * @param project the project, or null for none
     * @param text the text that names must have, whatever its case; empty for all
     * @return the nodes
     */
    static ProjectTree of(ProjectModel project, String text)
    {
        if (project == null)
        {
            return new ProjectTree(new NavigatorNode.ProjectNode("No Project", 0), "");
        }

        String filter = text.toLowerCase(Locale.ROOT);
        List<ClassEntryModel> classes = project.getAllClasses().stream().filter(entry -> !JdkClassFilter.isJdkClass(entry.getClassName()) && matches(entry, filter)).sorted(Comparator.comparing(ClassEntryModel::getClassName)).collect(Collectors.toList());
        List<ResourceEntryModel> resources = project.getAllResources().stream().filter(resource -> hasText(resource.getPath(), filter)).sorted(Comparator.comparing(ResourceEntryModel::getPath)).collect(Collectors.toList());

        ProjectTree tree = new ProjectTree(new NavigatorNode.ProjectNode(project.getProjectName(), classes.size()), filter);
        tree.addClasses(classes);
        if (!resources.isEmpty())
        {
            tree.addResources(resources);
        }
        return tree;
    }

    private static boolean matches(ClassEntryModel entry, String filter)
    {
        return hasText(entry.getClassName(), filter) || entry.getMethods().stream().map(MethodEntryModel::getName).anyMatch(name -> hasText(name, filter));
    }

    private static boolean hasText(String name, String filter)
    {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.contains(filter) || lower.replace('/', '.').contains(filter);
    }

    private void addClasses(List<ClassEntryModel> classes)
    {
        Folder<ClassEntryModel> packages = new Folder<>();
        classes.forEach(entry -> packages.at(entry.getPackageName(), '.').files.add(entry));

        packages.folders.forEach((name, folder) -> addFolder(root, name, name, folder, '.', NavigatorNode.PackageNode::new, this::nodeOf));
        if (!packages.files.isEmpty())
        {
            NavigatorNode unnamed = added(root, new NavigatorNode.PackageNode("", DEFAULT_PACKAGE));
            packages.files.forEach(entry -> added(unnamed, nodeOf(entry)));
        }
    }

    private NavigatorNode nodeOf(ClassEntryModel entry)
    {
        return new NavigatorNode.ClassNode(entry, hasText(entry.getClassName(), filter) ? "" : filter);
    }

    private void addResources(List<ResourceEntryModel> resources)
    {
        Folder<ResourceEntryModel> folders = new Folder<>();
        resources.forEach(resource -> folders.at(resource.getDirectory(), '/').files.add(resource));

        NavigatorNode top = added(root, new NavigatorNode.ResourcesRootNode(resources.size()));
        folders.folders.forEach((name, folder) -> addFolder(top, name, name, folder, '/', NavigatorNode.ResourceFolderNode::new, NavigatorNode.ResourceNode::new));
        folders.files.forEach(resource -> added(top, new NavigatorNode.ResourceNode(resource)));
    }

    private <T> void addFolder(NavigatorNode parent, String path, String label, Folder<T> folder, char separator, BiFunction<String, String, NavigatorNode> folderNode, Function<T, NavigatorNode> fileNode)
    {
        String fullPath = path;
        String fullLabel = label;
        Folder<T> shown = folder;
        while (shown.files.isEmpty() && shown.folders.size() == 1)
        {
            String only = shown.folders.keySet().iterator().next();
            fullPath += separator + only;
            fullLabel += separator + only;
            shown = shown.folders.get(only);
        }

        String shownPath = fullPath;
        NavigatorNode node = added(parent, folderNode.apply(fullPath, fullLabel));
        shown.folders.forEach((name, child) -> addFolder(node, shownPath + separator + name, name, child, separator, folderNode, fileNode));
        shown.files.forEach(file -> added(node, fileNode.apply(file)));
    }

    private NavigatorNode added(NavigatorNode parent, NavigatorNode node)
    {
        parent.add(node);
        nodes.put(node.getKey(), node);
        return node;
    }

    /**
     * Finds a class.
     *
     * @param className the internal name of the class
     * @return its node, or null if it is not among them
     */
    NavigatorNode findClass(String className)
    {
        return nodes.get(NavigatorNode.ClassNode.keyOf(className));
    }

    /**
     * Finds the node that stands for the same thing as one of another tree.
     *
     * @param other the other node
     * @return the node here, or null if there is none
     */
    NavigatorNode find(NavigatorNode other)
    {
        for (NavigatorNode owner = other; owner != null; owner = (NavigatorNode) owner.getParent())
        {
            NavigatorNode here = owner == other.getRoot() ? root : nodes.get(owner.getKey());
            if (here != null)
            {
                return owner == other || owner instanceof NavigatorNode.ClassNode ? here.find(other.getKey()) : null;
            }
        }
        return null;
    }

    /** What lies in a package or folder. */
    private static final class Folder<T>
    {

        private final Map<String, Folder<T>> folders = new TreeMap<>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        private final List<T> files = new ArrayList<>();

        private Folder<T> at(String path, char separator)
        {
            Folder<T> folder = this;
            int start = 0;
            while (start < path.length())
            {
                int end = path.indexOf(separator, start);
                end = end < 0 ? path.length() : end;
                folder = folder.folders.computeIfAbsent(path.substring(start, end), name -> new Folder<>());
                start = end + 1;
            }
            return folder;
        }
    }
}
