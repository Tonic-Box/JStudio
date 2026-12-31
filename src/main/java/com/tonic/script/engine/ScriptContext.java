package com.tonic.script.engine;

import java.util.HashMap;
import java.util.Map;
import lombok.AllArgsConstructor;

/** The variables of one scope of a script, inside those of the scope around it. */
public final class ScriptContext
{

    private final ScriptContext outer;
    private final Map<String, Variable> variables = new HashMap<>();

    /**
     * Creates a scope.
     *
     * @param outer the scope around it, or null for the outermost one
     */
    public ScriptContext(ScriptContext outer)
    {
        this.outer = outer;
    }

    /**
     * Declares a variable in this scope, hiding one of the same name around it.
     *
     * @param name its name
     * @param value its value
     * @param constant whether it cannot be assigned again
     */
    public void declare(String name, ScriptValue value, boolean constant)
    {
        variables.put(name, new Variable(value, constant));
    }

    /**
     * Reads a variable.
     *
     * @param name its name
     * @return its value
     * @throws ScriptException if it was not declared
     */
    public ScriptValue get(String name)
    {
        return require(name).value;
    }

    /**
     * Assigns a variable.
     *
     * @param name its name
     * @param value the new value
     * @throws ScriptException if it was not declared or is a constant
     */
    public void set(String name, ScriptValue value)
    {
        Variable variable = require(name);
        if (variable.constant)
        {
            throw new ScriptException("'" + name + "' is a constant and cannot be assigned");
        }
        variable.value = value;
    }

    private Variable require(String name)
    {
        for (ScriptContext scope = this; scope != null; scope = scope.outer)
        {
            Variable variable = scope.variables.get(name);
            if (variable != null)
            {
                return variable;
            }
        }
        throw new ScriptException("'" + name + "' is not defined");
    }

    @AllArgsConstructor
    private static final class Variable
    {
        private ScriptValue value;
        private final boolean constant;
    }
}
