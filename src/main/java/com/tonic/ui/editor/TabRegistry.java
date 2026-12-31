package com.tonic.ui.editor;

import com.tonic.model.ClassEntryModel;
import com.tonic.ui.editor.resource.ResourceEditorTab;

import javax.swing.JComponent;
import java.awt.Component;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class TabRegistry
{

    enum Kind
    {CLASS, RESOURCE, CUSTOM, WELCOME, NONE}

    private final Map<String, EditorTab> openTabs = new HashMap<>();
    private final Map<String, ResourceEditorTab> openResourceTabs = new HashMap<>();
    private final Map<String, JComponent> customViews = new HashMap<>();
    private Component welcomeTab;

    void setWelcomeTab(Component welcomeTab)
    {
        this.welcomeTab = welcomeTab;
    }

    EditorTab getClassTab(String className)
    {
        return openTabs.get(className);
    }

    EditorTab getClassTab(ClassEntryModel entry)
    {
        return openTabs.values().stream().filter(tab -> tab.getClassEntry() == entry).findFirst().orElseGet(() -> openTabs.get(entry.getClassName()));
    }

    void putClassTab(String className, EditorTab tab)
    {
        openTabs.put(className, tab);
    }

    boolean removeClassTab(EditorTab tab)
    {
        return openTabs.values().remove(tab);
    }

    void classesRenamed(Map<String, String> oldToNewNames)
    {
        Map<String, EditorTab> renamed = new HashMap<>();
        oldToNewNames.forEach((oldName, newName) ->
        {
            EditorTab tab = openTabs.remove(oldName);
            if (tab != null)
            {
                renamed.put(newName, tab);
            }
        });
        openTabs.putAll(renamed);
    }

    List<EditorTab> classTabs()
    {
        return new ArrayList<>(openTabs.values());
    }

    List<ResourceEditorTab> resourceTabs()
    {
        return new ArrayList<>(openResourceTabs.values());
    }

    ResourceEditorTab getResourceTab(String path)
    {
        return openResourceTabs.get(path);
    }

    void putResourceTab(String path, ResourceEditorTab tab)
    {
        openResourceTabs.put(path, tab);
    }

    void removeResourceTab(String path)
    {
        openResourceTabs.remove(path);
    }

    JComponent getCustomView(String id)
    {
        return customViews.get(id);
    }

    void putCustomView(String id, JComponent view)
    {
        customViews.put(id, view);
    }

    void removeCustomView(String id)
    {
        customViews.remove(id);
    }

    boolean isEmpty()
    {
        return openTabs.isEmpty() && openResourceTabs.isEmpty() && customViews.isEmpty();
    }

    List<Component> bodies()
    {
        List<Component> out = new ArrayList<>();
        out.addAll(openTabs.values());
        out.addAll(openResourceTabs.values());
        out.addAll(customViews.values());
        return out;
    }

    boolean isWelcome(Component component)
    {
        return component == welcomeTab;
    }

    String customViewId(Component content)
    {
        for (Map.Entry<String, JComponent> entry : customViews.entrySet())
        {
            if (entry.getValue() == content)
            {
                return entry.getKey();
            }
        }
        return null;
    }

    Kind classify(Component content)
    {
        if (content == null || content == welcomeTab)
        {
            return content == welcomeTab ? Kind.WELCOME : Kind.NONE;
        }
        if (content instanceof EditorTab)
        {
            return Kind.CLASS;
        }
        if (content instanceof ResourceEditorTab)
        {
            return Kind.RESOURCE;
        }
        return customViewId(content) != null ? Kind.CUSTOM : Kind.NONE;
    }
}
