package com.tonic.plugin.context;

import com.tonic.plugin.api.PluginConfig;
import com.tonic.service.ConsoleLogService;
import com.tonic.util.Failures;
import com.tonic.util.JStudioPaths;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/** The settings of a plugin, as text by key. */
public final class MapPluginConfig implements PluginConfig
{

    private final Map<String, String> properties;

    private MapPluginConfig(Map<String, String> properties)
    {
        this.properties = Collections.unmodifiableMap(properties);
    }

    /**
     * Reads a plugin's properties file, if there is one.
     *
     * @param pluginId the plugin's id, which the file is named after
     * @param overrides settings that stand over those of the file
     * @return the settings
     */
    public static MapPluginConfig load(String pluginId, Map<String, String> overrides)
    {
        Map<String, String> values = new HashMap<>();
        try
        {
            Path file = JStudioPaths.pluginsDir().resolve(pluginId + ".properties");
            if (Files.isRegularFile(file))
            {
                Properties read = new Properties();
                try (Reader reader = Files.newBufferedReader(file))
                {
                    read.load(reader);
                }
                read.stringPropertyNames().forEach(key -> values.put(key, read.getProperty(key)));
            }
        }
        catch (IOException | IllegalArgumentException e)
        {
            ConsoleLogService.getInstance().error("The settings of the plugin " + pluginId + " could not be read: " + Failures.describe(e));
        }
        values.putAll(overrides);
        return new MapPluginConfig(values);
    }

    @Override
    public Optional<String> getString(String key)
    {
        return Optional.ofNullable(properties.get(key));
    }

    @Override
    public String getString(String key, String defaultValue)
    {
        return properties.getOrDefault(key, defaultValue);
    }

    @Override
    public Optional<Integer> getInt(String key)
    {
        String value = properties.get(key);
        if (value == null) return Optional.empty();
        try
        {
            return Optional.of(Integer.parseInt(value));
        }
        catch (NumberFormatException e)
        {
            return Optional.empty();
        }
    }

    @Override
    public int getInt(String key, int defaultValue)
    {
        return getInt(key).orElse(defaultValue);
    }

    @Override
    public Optional<Boolean> getBoolean(String key)
    {
        String value = properties.get(key);
        if (value == null) return Optional.empty();
        return Optional.of(Boolean.parseBoolean(value));
    }

    @Override
    public boolean getBoolean(String key, boolean defaultValue)
    {
        return getBoolean(key).orElse(defaultValue);
    }

    @Override
    public Optional<Double> getDouble(String key)
    {
        String value = properties.get(key);
        if (value == null) return Optional.empty();
        try
        {
            return Optional.of(Double.parseDouble(value));
        }
        catch (NumberFormatException e)
        {
            return Optional.empty();
        }
    }

    @Override
    public double getDouble(String key, double defaultValue)
    {
        return getDouble(key).orElse(defaultValue);
    }

    @Override
    public List<String> getStringList(String key)
    {
        String value = properties.get(key);
        if (value == null || value.isEmpty()) return Collections.emptyList();
        return Arrays.asList(value.split(","));
    }

    @Override
    public Map<String, String> getAll()
    {
        return properties;
    }

    @Override
    public boolean has(String key)
    {
        return properties.containsKey(key);
    }
}
