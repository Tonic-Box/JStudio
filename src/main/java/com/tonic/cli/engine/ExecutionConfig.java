package com.tonic.cli.engine;

import com.tonic.plugin.api.TransformerPlugin.TransformScope;
import lombok.Builder;
import lombok.Getter;

import java.io.File;
import java.util.Map;

/** The settings for one headless run: the target, where its plugins come from, what they are given and where classes go afterwards. */
@Getter
@Builder
public class ExecutionConfig
{

    private final File target;
    /** The jar or script to run, or null to run those in the plugin directory. */
    private final File plugin;
    private final File pluginDir;
    /** What transformer plugins may change; anything but everything is refused by other plugins. */
    @Builder.Default
    private final TransformScope scope = TransformScope.all();
    /** The settings plugins read, over those in their properties files. */
    @Builder.Default
    private final Map<String, String> properties = Map.of();
    /** Where the classes are written after a run that went well, or null for nowhere. */
    private final File exportDir;
    /** Whether plugins log debug messages and failures print their stack traces. */
    private final boolean verbose;
    /** Whether the target becomes the application's current project, which the VM debugging API needs; false keeps parallel runs from sharing it. */
    @Builder.Default
    private final boolean publishProject = true;
}
