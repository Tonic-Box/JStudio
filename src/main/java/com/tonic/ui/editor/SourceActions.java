package com.tonic.ui.editor;

import com.tonic.model.Symbol;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;

/** What the source of a class has the main window do, also when it is shown in a window torn out of that. */
public interface SourceActions
{
    /**
     * Runs the main method of a class in a JVM of its own.
     *
     * @param classEntry the class
     */
    void run(ClassEntryModel classEntry);

    /** Simulates the method at the caret, or the whole class. */
    void analyze();

    /**
     * Goes to a declaration.
     *
     * @param symbol the class, method or field
     */
    void open(Symbol symbol);

    /**
     * Goes to what overrides or implements a method, or extends or implements a class.
     *
     * @param symbol the class or method
     */
    void goToImplementation(Symbol symbol);

    /**
     * Shows what a class extends and implements, and what extends and implements it.
     *
     * @param symbol the class, or a member of it
     */
    void showHierarchy(Symbol symbol);

    /**
     * Lists the calls of a method while a JVM is attached, or stops to.
     *
     * @param symbol the method, or a class for all its methods
     */
    void toggleTrace(Symbol symbol);

    /**
     * Asks for a new name for a class.
     *
     * @param classEntry the class
     */
    void rename(ClassEntryModel classEntry);

    /**
     * Asks for a new name for a method.
     *
     * @param method the method
     */
    void rename(MethodEntryModel method);

    /**
     * Asks for a new name for a field.
     *
     * @param field the field
     */
    void rename(FieldEntryModel field);
}
