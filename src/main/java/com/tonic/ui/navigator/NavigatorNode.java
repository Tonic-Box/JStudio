package com.tonic.ui.navigator;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.RunnableOverlayIcon;
import lombok.Getter;

import javax.swing.Icon;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.TreeNode;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** A node of the class navigator tree, which supplies its own label, icon and tooltip. */
public abstract class NavigatorNode extends DefaultMutableTreeNode
{

    /**
     * Creates a node.
     *
     * @param userObject the model object the node stands for
     */
    public NavigatorNode(Object userObject)
    {
        super(userObject);
    }

    /**
     * Gives the tree label.
     *
     * @return the label text
     */
    public abstract String getDisplayText();

    /**
     * Gives the tree icon.
     *
     * @return the icon
     */
    public abstract Icon getIcon();

    /**
     * Gives the hover text.
     *
     * @return the tooltip text
     */
    public abstract String getTooltip();

    @Override
    public String toString()
    {
        return getDisplayText();
    }

    protected static String plainText(String text)
    {
        if (text == null)
        {
            return "";
        }
        return text.regionMatches(true, 0, "<html>", 0, 6) ? "\u200B" + text : text;
    }

    /**
     * Names what the node stands for, the same way in every tree.
     *
     * @return the name, which no other node of the tree has
     */
    public abstract String getKey();

    /**
     * Names what counts as open when the node is.
     *
     * @return the keys, the node's own among them
     */
    Set<String> getOpenKeys()
    {
        return Set.of(getKey());
    }

    /**
     * Tells whether the node is only shown for what is inside it, when the tree is filtered.
     *
     * @return true if it should be open then
     */
    boolean leadsToMatch()
    {
        return true;
    }

    /**
     * Finds a node in this one.
     *
     * @param key the node's key
     * @return the node, which can be this one or lie up to two levels below, or null if there is none
     */
    NavigatorNode find(String key)
    {
        if (key.equals(getKey()))
        {
            return this;
        }
        for (TreeNode group : Collections.list(children()))
        {
            for (TreeNode member : Collections.list(group.children()))
            {
                if (key.equals(((NavigatorNode) member).getKey()))
                {
                    return (NavigatorNode) member;
                }
            }
            if (key.equals(((NavigatorNode) group).getKey()))
            {
                return (NavigatorNode) group;
            }
        }
        return null;
    }

    private static Set<String> pathKeys(String prefix, String path, char separator)
    {
        Set<String> keys = new HashSet<>();
        for (int end = path.indexOf(separator); end >= 0; end = path.indexOf(separator, end + 1))
        {
            keys.add(prefix + path.substring(0, end));
        }
        keys.add(prefix + path);
        return keys;
    }

    /** The root node: the project name and its class count. */
    public static class ProjectNode extends NavigatorNode
    {
        private final String name;
        private final int classCount;

        /**
         * Creates the root.
         *
         * @param name the project name
         * @param classCount the number of classes, shown in the label
         */
        public ProjectNode(String name, int classCount)
        {
            super(name);
            this.name = name;
            this.classCount = classCount;
        }

        @Override
        public String getKey()
        {
            return "project";
        }

        @Override
        public String getDisplayText()
        {
            return name + " (" + classCount + " classes)";
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon("package");
        }

        @Override
        public String getTooltip()
        {
            return name + " - " + classCount + " classes";
        }
    }

    /** A package node. One node stands for a package and those around it that hold nothing else. */
    public static class PackageNode extends NavigatorNode
    {
        private static final String PREFIX = "package ";

        @Getter
        private final String packageName;
        private final String displayName;

        /**
         * Creates a package node.
         *
         * @param packageName the dotted package name, empty for the default package
         * @param displayName the label, which leaves out the packages above
         */
        public PackageNode(String packageName, String displayName)
        {
            super(packageName);
            this.packageName = packageName;
            this.displayName = displayName;
        }

        @Override
        public String getKey()
        {
            return PREFIX + packageName;
        }

        @Override
        Set<String> getOpenKeys()
        {
            return pathKeys(PREFIX, packageName, '.');
        }

        @Override
        public String getDisplayText()
        {
            return plainText(displayName);
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon("package");
        }

        @Override
        public String getTooltip()
        {
            return plainText(packageName.isEmpty() ? displayName : packageName);
        }
    }

    /** A class node, which adds the members of the class once they are looked at; its icon carries a run overlay when the class has a main method. */
    public static class ClassNode extends NavigatorNode
    {
        @Getter
        private final ClassEntryModel classEntry;
        private final String filter;
        private boolean membersLoaded;

        /**
         * Creates a class node.
         *
         * @param classEntry the class
         * @param filter the text, in lower case, that methods must have in their name to be listed; empty to list all members
         */
        public ClassNode(ClassEntryModel classEntry, String filter)
        {
            super(classEntry);
            this.classEntry = classEntry;
            this.filter = filter;
        }

        @Override
        public String getKey()
        {
            return keyOf(classEntry.getClassName());
        }

        /**
         * Names a class as its node does.
         *
         * @param className the internal name of the class
         * @return the key of its node
         */
        static String keyOf(String className)
        {
            return "class " + className;
        }

        @Override
        boolean leadsToMatch()
        {
            return !filter.isEmpty();
        }

        @Override
        public int getChildCount()
        {
            loadMembers();
            return super.getChildCount();
        }

        @Override
        public TreeNode getChildAt(int index)
        {
            loadMembers();
            return super.getChildAt(index);
        }

        @Override
        public Enumeration<TreeNode> children()
        {
            loadMembers();
            return super.children();
        }

        private void loadMembers()
        {
            if (membersLoaded)
            {
                return;
            }
            membersLoaded = true;
            List<MethodEntryModel> methods = classEntry.getMethods().stream().filter(method -> method.getName().toLowerCase(Locale.ROOT).contains(filter)).collect(Collectors.toList());
            addGroup("Fields", "field", filter.isEmpty() ? classEntry.getFields().stream().map(FieldNode::new) : Stream.empty());
            addGroup("Constructors", "constructor", methods.stream().filter(MethodEntryModel::isConstructor).map(MethodNode::new));
            addGroup("Static Initializers", "constructor", methods.stream().filter(MethodEntryModel::isStaticInitializer).map(MethodNode::new));
            addGroup("Methods", "method_public", methods.stream().filter(method -> !method.isConstructor() && !method.isStaticInitializer()).map(MethodNode::new));
        }

        private void addGroup(String name, String icon, Stream<? extends NavigatorNode> members)
        {
            CategoryNode group = new CategoryNode(getKey(), name, Icons.getIcon(icon));
            members.forEach(group::add);
            if (group.getChildCount() > 0)
            {
                add(group);
            }
        }

        @Override
        public String getDisplayText()
        {
            return plainText(classEntry.getSimpleName());
        }

        @Override
        public Icon getIcon()
        {
            Icon icon = Icons.getIcon(classEntry.getIconKey());
            return classEntry.hasMainMethod()
                    ? new RunnableOverlayIcon(icon) : icon;
        }

        @Override
        public String getTooltip()
        {
            return plainText(classEntry.getClassName());
        }
    }

    /** A method node; its tooltip adds the complexity summary when metrics exist. */
    @Getter
    public static class MethodNode extends NavigatorNode
    {
        private final MethodEntryModel methodEntry;

        /**
         * Creates a method node.
         *
         * @param methodEntry the method
         */
        public MethodNode(MethodEntryModel methodEntry)
        {
            super(methodEntry);
            this.methodEntry = methodEntry;
        }

        @Override
        public String getKey()
        {
            return ClassNode.keyOf(methodEntry.getOwner().getClassName()) + "\n" + methodEntry.getName() + methodEntry.getDescriptor();
        }

        @Override
        public String getDisplayText()
        {
            return plainText(methodEntry.getDisplaySignature());
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon(methodEntry.getIconKey());
        }

        @Override
        public String getTooltip()
        {
            return plainText(methodEntry.getName() + methodEntry.getDescriptor());
        }
    }

    /** A field node, labelled name: type. */
    @Getter
    public static class FieldNode extends NavigatorNode
    {
        private final FieldEntryModel fieldEntry;

        /**
         * Creates a field node.
         *
         * @param fieldEntry the field
         */
        public FieldNode(FieldEntryModel fieldEntry)
        {
            super(fieldEntry);
            this.fieldEntry = fieldEntry;
        }

        @Override
        public String getKey()
        {
            return ClassNode.keyOf(fieldEntry.getOwner().getClassName()) + "\n" + fieldEntry.getName() + " " + fieldEntry.getDescriptor();
        }

        @Override
        public String getDisplayText()
        {
            return plainText(fieldEntry.getName() + ": " + fieldEntry.getDisplayType());
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon(fieldEntry.getIconKey());
        }

        @Override
        public String getTooltip()
        {
            return plainText(fieldEntry.getName() + " : " + fieldEntry.getDescriptor());
        }
    }

    /** A grouping node such as Fields or Methods. */
    public static class CategoryNode extends NavigatorNode
    {
        private final String ownerKey;
        private final String name;
        private final Icon icon;

        /**
         * Creates a grouping node.
         *
         * @param ownerKey the key of the node it is for
         * @param name the label
         * @param icon the icon
         */
        public CategoryNode(String ownerKey, String name, Icon icon)
        {
            super(name);
            this.ownerKey = ownerKey;
            this.name = name;
            this.icon = icon;
        }

        @Override
        public String getKey()
        {
            return ownerKey + "\n" + name;
        }

        @Override
        public String getDisplayText()
        {
            return name;
        }

        @Override
        public Icon getIcon()
        {
            return icon;
        }

        @Override
        public String getTooltip()
        {
            return name;
        }
    }

    /** The root of the non-class resources, labelled with their count. */
    @Getter
    public static class ResourcesRootNode extends NavigatorNode
    {
        private final int resourceCount;

        /**
         * Creates the resources root.
         *
         * @param resourceCount the number of resource files
         */
        public ResourcesRootNode(int resourceCount)
        {
            super("Resources");
            this.resourceCount = resourceCount;
        }

        @Override
        public String getKey()
        {
            return "resources";
        }

        @Override
        public String getDisplayText()
        {
            return "Resources (" + resourceCount + ")";
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon("resource");
        }

        @Override
        public String getTooltip()
        {
            return resourceCount + " resource files";
        }
    }

    /** A resource folder node. One node stands for a folder and those around it that hold nothing else. */
    public static class ResourceFolderNode extends NavigatorNode
    {
        private static final String PREFIX = "folder ";

        @Getter
        private final String folderPath;
        private final String displayName;

        /**
         * Creates a folder node.
         *
         * @param folderPath the folder's path in the archive, with slashes
         * @param displayName the label, which leaves out the folders above
         */
        public ResourceFolderNode(String folderPath, String displayName)
        {
            super(folderPath);
            this.folderPath = folderPath;
            this.displayName = displayName;
        }

        @Override
        public String getKey()
        {
            return PREFIX + folderPath;
        }

        @Override
        Set<String> getOpenKeys()
        {
            return pathKeys(PREFIX, folderPath, '/');
        }

        @Override
        public String getDisplayText()
        {
            return plainText(displayName);
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon("package");
        }

        @Override
        public String getTooltip()
        {
            return plainText(folderPath);
        }
    }

    /** A resource file node; its tooltip shows the path and size. */
    @Getter
    public static class ResourceNode extends NavigatorNode
    {
        private final ResourceEntryModel resource;

        /**
         * Creates a resource node.
         *
         * @param resource the resource file
         */
        public ResourceNode(ResourceEntryModel resource)
        {
            super(resource);
            this.resource = resource;
        }

        @Override
        public String getKey()
        {
            return "resource " + resource.getPath();
        }

        @Override
        public String getDisplayText()
        {
            return plainText(resource.getName());
        }

        @Override
        public Icon getIcon()
        {
            return Icons.getIcon(resource.getIconKey());
        }

        @Override
        public String getTooltip()
        {
            return plainText(resource.getPath() + " (" + resource.getFormattedSize() + ")");
        }
    }
}
