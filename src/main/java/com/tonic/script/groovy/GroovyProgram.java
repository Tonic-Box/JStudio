package com.tonic.script.groovy;

import com.tonic.plugin.api.PluginContext;
import com.tonic.plugin.context.ScriptVariables;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptSyntaxException;
import com.tonic.script.engine.ScriptValue;
import com.tonic.script.run.ScriptProgram;
import com.tonic.util.Failures;
import groovy.lang.Binding;
import groovy.lang.GroovyClassLoader;
import groovy.lang.MissingPropertyException;
import groovy.transform.ThreadInterrupt;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.codehaus.groovy.control.CompilationFailedException;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.MultipleCompilationErrorsException;
import org.codehaus.groovy.control.customizers.ASTTransformationCustomizer;
import org.codehaus.groovy.control.messages.ExceptionMessage;
import org.codehaus.groovy.control.messages.Message;
import org.codehaus.groovy.control.messages.SyntaxErrorMessage;
import org.codehaus.groovy.runtime.InvokerHelper;
import org.codehaus.groovy.runtime.InvokerInvocationException;
import org.codehaus.groovy.syntax.SyntaxException;

/** A script written in Groovy. It finds the plugin interfaces and the script helpers as variables, and can use every Java class JStudio has. */
public final class GroovyProgram implements ScriptProgram
{

    private static final String SOURCE_NAME = "JStudioScript.groovy";

    private final Class<?> type;

    /**
     * Compiles a script.
     *
     * @param source the source
     * @throws ScriptSyntaxException if it does not compile
     */
    public GroovyProgram(String source) throws ScriptSyntaxException
    {
        CompilerConfiguration configuration = new CompilerConfiguration();
        configuration.setScriptBaseClass(GroovyScriptBase.class.getName());
        configuration.addCompilationCustomizers(new ASTTransformationCustomizer(ThreadInterrupt.class));
        try
        {
            type = new GroovyClassLoader(GroovyProgram.class.getClassLoader(), configuration).parseClass(source, SOURCE_NAME);
        }
        catch (MultipleCompilationErrorsException e)
        {
            throw new ScriptSyntaxException(e.getErrorCollector().getErrors().stream().map(GroovyProgram::describe).collect(Collectors.toList()));
        }
        catch (CompilationFailedException e)
        {
            throw new ScriptSyntaxException(List.of(Failures.describe(e)));
        }
    }

    private static String describe(Message problem)
    {
        if (problem instanceof SyntaxErrorMessage)
        {
            SyntaxException cause = ((SyntaxErrorMessage) problem).getCause();
            return "Line " + cause.getStartLine() + ": " + cause.getOriginalMessage();
        }
        return problem instanceof ExceptionMessage ? Failures.describe(((ExceptionMessage) problem).getCause()) : String.valueOf(problem);
    }

    @Override
    public void run(ScriptHelpers helpers, ScriptConsole console, PluginContext context, Runnable checkpoint)
    {
        Map<String, Object> objects = new LinkedHashMap<>();
        helpers.getObjects().forEach((name, helper) -> objects.put(name, GroovyValues.toGroovy(helper)));
        Binding variables = new Binding(new LinkedHashMap<>(objects));
        variables.setVariable("helpers", objects);
        variables.setVariable("target", GroovyValues.toGroovy(ScriptValue.of(helpers.getTarget())));
        ScriptVariables.bind(variables, context);

        Object script = InvokerHelper.createScript(type, variables);
        if (script instanceof GroovyScriptBase)
        {
            GroovyScriptBase base = (GroovyScriptBase) script;
            base.writeTo(console);
            base.run();
            base.endLine();
        }
        else
        {
            ((groovy.lang.Script) script).run();
        }
    }

    @Override
    public String explain(Throwable failure)
    {
        Throwable cause = failure;
        while (cause instanceof InvokerInvocationException && cause.getCause() != null)
        {
            cause = cause.getCause();
        }
        String line = Stream.iterate(cause, each -> each != null, Throwable::getCause).flatMap(each -> Stream.of(each.getStackTrace())).filter(frame -> SOURCE_NAME.equals(frame.getFileName()) && frame.getLineNumber() > 0).findFirst().map(frame -> "Line " + frame.getLineNumber() + ": ").orElse("");
        return line + reasonOf(cause);
    }

    private static String reasonOf(Throwable cause)
    {
        if (cause instanceof StackOverflowError)
        {
            return "The script calls itself too deeply";
        }
        if (cause instanceof MissingPropertyException)
        {
            return "There is nothing called '" + ((MissingPropertyException) cause).getProperty() + "'";
        }
        return cause instanceof ScriptException || cause instanceof AssertionError ? cause.getMessage() : cause.getClass().getSimpleName() + ": " + cause.getMessage();
    }
}
