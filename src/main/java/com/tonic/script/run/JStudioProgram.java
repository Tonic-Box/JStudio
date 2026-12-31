package com.tonic.script.run;

import com.tonic.plugin.api.PluginContext;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptAST;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptContext;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptInterpreter;
import com.tonic.script.engine.ScriptParser;
import com.tonic.script.engine.ScriptSyntaxException;
import com.tonic.script.engine.ScriptValue;
import com.tonic.script.engine.StandardLibrary;
import com.tonic.util.Failures;
import java.util.List;

final class JStudioProgram implements ScriptProgram
{

    private final List<ScriptAST> statements;

    JStudioProgram(String source) throws ScriptSyntaxException
    {
        this.statements = ScriptParser.parse(source);
    }

    @Override
    public void run(ScriptHelpers helpers, ScriptConsole console, PluginContext context, Runnable checkpoint)
    {
        ScriptInterpreter interpreter = new ScriptInterpreter(checkpoint);
        ScriptContext globals = interpreter.getGlobals();
        StandardLibrary.declareIn(globals, console);
        globals.declare("context", ScriptValue.of(helpers.getTarget()), true);
        helpers.getObjects().forEach((name, helper) -> globals.declare(name, helper, true));
        interpreter.run(statements);
    }

    @Override
    public String explain(Throwable failure)
    {
        if (failure instanceof StackOverflowError)
        {
            return "The script calls itself too deeply";
        }
        return failure instanceof ScriptException ? ((ScriptException) failure).describe() : Failures.describe(failure);
    }
}
