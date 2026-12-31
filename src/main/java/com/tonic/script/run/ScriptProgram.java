package com.tonic.script.run;

import com.tonic.plugin.api.PluginContext;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptConsole;

/** A script that was read without a mistake and can be run once. */
public interface ScriptProgram
{

    /**
     * Runs the script from top to bottom. The handlers it gives the helpers are called afterwards.
     *
     * @param helpers what JStudio offers to scripts
     * @param console where the script writes messages
     * @param context the plugin interfaces
     * @param checkpoint called often while the script runs; throws a CancellationException when the script is to stop
     */
    void run(ScriptHelpers helpers, ScriptConsole console, PluginContext context, Runnable checkpoint);

    /**
     * Explains a failure of the script or of one of its handlers.
     *
     * @param failure the failure
     * @return the explanation, with the line where it is known
     */
    String explain(Throwable failure);
}
