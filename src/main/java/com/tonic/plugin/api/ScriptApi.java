package com.tonic.plugin.api;

import lombok.Getter;

import java.util.List;

/** Writes, lists, reads and runs the user's scripts of the Script Editor; only run changes the project, and what goes wrong in a run comes back as its result. */
public interface ScriptApi
{

    /**
     * Describes the script languages and everything scripts can use, as the help of the Script Editor does.
     *
     * @return the text, in Markdown
     */
    String getReference();

    /**
     * Saves a user script in place of the one with the same name, and has the Script Editor open it.
     *
     * @param name the script name, or null or blank for "Plugin Script"
     * @param language jstudio or groovy, or null or blank to go by the script's // @language: comment, without which it is jstudio
     * @param content the script source, or null for an empty script
     * @return the name saved under, trimmed
     * @throws IllegalArgumentException if there is no such language
     * @throws IllegalStateException if the script file cannot be written
     */
    String write(String name, String language, String content);

    /**
     * Lists the saved user scripts.
     *
     * @return a new list, empty when there are none
     */
    List<ScriptInfo> list();

    /**
     * Returns a saved script's source.
     *
     * @param name the script name, matched exactly
     * @return the source, or null when no script has the name
     */
    String read(String name);

    /**
     * Runs a saved script, or else inline content, and applies the changes of its handlers to a part of the open project. The call waits for the end of the script, so it must not be made on the event dispatch thread. The output is also shown in the Script Console, where the user can stop the script. Groovy scripts can do anything a program can, so the user is shown each one and asked first.
     *
     * @param name a saved script's name, or null or blank to run content instead
     * @param content inline source, used only when name is null or blank
     * @param language the language of inline content, as for write; ignored for a saved script
     * @param scope all, class or method, ignoring case; null or blank means all
     * @param className the target class for class and method scope, internal or dotted
     * @param methodName the target method's name for method scope
     * @param methodDescriptor the target method's descriptor, or null or blank to take the first method with the name
     * @return how many changes were made, the output and whether an error was reported; an error result with no changes when the script could not be run
     */
    RunResult run(String name, String content, String language, String scope, String className, String methodName, String methodDescriptor);

    /** A saved script's name, language and description. */
    @Getter
    final class ScriptInfo
    {
        private final String name;
        private final String language;
        private final String description;

        /**
         * Creates the metadata.
         *
         * @param name the script name
         * @param language jstudio or groovy
         * @param description the script's description
         */
        public ScriptInfo(String name, String language, String description)
        {
            this.name = name;
            this.language = language;
            this.description = description;
        }
    }

    /** The outcome of a script run. */
    @Getter
    final class RunResult
    {
        private final int modifications;
        private final String output;
        private final boolean error;

        /**
         * Creates a result.
         *
         * @param modifications how many changes the run applied
         * @param output what the script wrote, cut after a million characters, or why it could not be run
         * @param error whether the script failed, was stopped or wrote an error
         */
        public RunResult(int modifications, String output, boolean error)
        {
            this.modifications = modifications;
            this.output = output;
            this.error = error;
        }
    }
}
