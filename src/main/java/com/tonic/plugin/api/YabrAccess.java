package com.tonic.plugin.api;

import java.util.List;
import java.util.Optional;

/** Direct access to the project's YABR bytecode model for plugins that need more than ProjectApi; YABR types come back as Object, and class lookups accept internal, dotted or suffix names as ProjectApi.getClass does. */
public interface YabrAccess
{

    /**
     * Returns a class-pool view over the project.
     *
     * @return the view, the same one for this instance
     */
    ClassPool getClassPool();

    /**
     * Finds a class's YABR ClassFile.
     *
     * @param name the class name, looked up as ProjectApi.getClass does
     * @return the ClassFile, or empty when the class is not found
     */
    Optional<Object> getClassFile(String name);

    /**
     * Lifts a method, as it is now, to SSA IR.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return the IRMethod, or empty when the class or method is not found or the method has no code
     * @throws RuntimeException if lifting the method fails
     */
    Optional<Object> liftToIR(String className, String methodName, String descriptor);

    /**
     * Returns the call graph of the whole project as it is now, building it if needed; can be slow on a large project.
     *
     * @return the YABR CallGraph, shared with the application
     */
    Object buildCallGraph();

    /**
     * Lifts a method to SSA and builds its data-flow graph.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return a new YABR DataFlowGraph, or null when the method is not found or has no code
     * @throws RuntimeException if lifting the method fails
     */
    Object buildDataFlowGraph(String className, String methodName, String descriptor);

    /**
     * Finds a method's YABR MethodEntry.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return the MethodEntry, or null when the class or method is not found
     */
    Object getMethodEntry(String className, String methodName, String descriptor);

    /**
     * Disassembles one method's bytecode.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @param verbose true to add line numbers, locals, frames and the exception table
     * @return the listing, or empty when the method is not found or has no code
     */
    Optional<String> disassembleMethod(String className, String methodName, String descriptor, boolean verbose);

    /**
     * Lifts one method to SSA and renders it as text, with blocks, phi nodes and instructions.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return the IR text, or empty when the class or method is not found
     */
    Optional<String> methodSsaIr(String className, String methodName, String descriptor);

    /**
     * Decompiles one method's body to source.
     *
     * @param className the declaring class
     * @param methodName the method's name
     * @param descriptor the method's JVM descriptor
     * @return the source, or empty when the method is not found, has no code, or recovery fails
     */
    Optional<String> methodAst(String className, String methodName, String descriptor);

    /**
     * Lists every class in the project.
     *
     * @return a new list of internal names, in no fixed order
     */
    List<String> getLoadedClassNames();

    /**
     * Serializes a class as it stands now, edits included.
     *
     * @param className the class name, looked up as ProjectApi.getClass does
     * @return the class file bytes, or an empty array when the class is not found
     * @throws RuntimeException if the class cannot be written
     */
    byte[] getClassBytes(String className);

    /**
     * Parses class file bytes and adds the class to the project, once an edit that is under way is done; better not called on the event thread.
     *
     * @param name the class name, used only in the error message
     * @param bytecode the class file bytes
     * @throws RuntimeException if the bytes do not parse or the class cannot be added
     */
    void addClass(String name, byte[] bytecode);

    /**
     * Removes a class from the project, its class list and its class pool, once an edit that is under way is done; does nothing when no class has that name.
     * Better not called on the event thread.
     *
     * @param name the class's exact internal name
     */
    void removeClass(String name);

    /** A class-pool view over the project, keyed by class name; its writes change the project itself. */
    interface ClassPool
    {

        /**
         * Lists every class in the project.
         *
         * @return a new list of internal names, in no fixed order
         */
        List<String> getClassNames();

        /**
         * Reports whether a class exists.
         *
         * @param name the class name, looked up as ProjectApi.getClass does, suffixes included
         * @return true when a class matches
         */
        boolean hasClass(String name);

        /**
         * Serializes a class as it stands now.
         *
         * @param name the class name, looked up as ProjectApi.getClass does
         * @return the class file bytes, or an empty array when the class is not found
         * @throws RuntimeException if the class cannot be written
         */
        byte[] getClassBytes(String name);

        /**
         * Finds a class's YABR ClassFile.
         *
         * @param name the class name, looked up as ProjectApi.getClass does
         * @return the ClassFile, or null when the class is not found
         */
        Object getClassNode(String name);

        /**
         * Parses class file bytes and adds the class to the project, once an edit that is under way is done; better not called on the event thread.
         *
         * @param name the class name, used only in the error message
         * @param bytecode the class file bytes
         * @throws RuntimeException if the bytes do not parse or the class cannot be added
         */
        void putClass(String name, byte[] bytecode);

        /**
         * Adds a YABR ClassFile to the project.
         *
         * @param name unused
         * @param classNode the ClassFile to add
         * @throws IllegalArgumentException if it is anything else
         */
        void putClassNode(String name, Object classNode);

        /**
         * Counts the project's classes.
         *
         * @return the class count
         */
        int size();
    }
}
