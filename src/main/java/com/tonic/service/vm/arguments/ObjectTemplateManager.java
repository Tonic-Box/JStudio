package com.tonic.service.vm.arguments;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.stream.Collectors;

/** The object templates saved since the start of the application, by name. */
public final class ObjectTemplateManager
{

    private static final ObjectTemplateManager INSTANCE = new ObjectTemplateManager();

    private final Map<String, ObjectTemplate> templates = new ConcurrentSkipListMap<>();

    private ObjectTemplateManager()
    {
    }

    /** @return the shared manager */
    public static ObjectTemplateManager getInstance()
    {
        return INSTANCE;
    }

    /**
     * Saves a template in place of any with the same name.
     *
     * @param template the template
     */
    public void saveTemplate(ObjectTemplate template)
    {
        templates.put(template.getName(), template);
    }

    /**
     * Looks up a template.
     *
     * @param name the template's name
     * @return the template, or null if there is none
     */
    public ObjectTemplate getTemplate(String name)
    {
        return templates.get(name);
    }

    /**
     * Lists the templates that make objects of a type.
     *
     * @param typeName the class's internal name, with slashes
     * @return their names, sorted
     */
    public List<String> getTemplateNamesForType(String typeName)
    {
        return templates.values().stream().filter(template -> template.getSpec().getTypeName().equals(typeName)).map(ObjectTemplate::getName).collect(Collectors.toList());
    }
}
