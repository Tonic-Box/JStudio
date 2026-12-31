package com.tonic.plugin.context;

import com.tonic.event.EventBus;
import com.tonic.event.events.ScriptConsoleEvent;
import com.tonic.event.events.ScriptWrittenEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.ScriptApi;
import com.tonic.script.reference.ScriptReference;
import com.tonic.script.run.ScriptLanguage;
import com.tonic.script.run.ScriptLaunch;
import com.tonic.script.run.ScriptOutcome;
import com.tonic.script.run.ScriptTarget;
import com.tonic.script.store.Script;
import com.tonic.script.store.ScriptStore;
import com.tonic.service.LogLevel;
import com.tonic.service.live.LiveAttachService;
import com.tonic.ui.script.ScriptApproval;
import com.tonic.util.Failures;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

/** The ScriptApi over the user's scripts. The editor and the Script Console follow it through events, so it also works without a window. */
@RequiredArgsConstructor
final class ScriptApiImpl implements ScriptApi
{

    private static final int MOST_OUTPUT = 1_000_000;

    private final String pluginId;
    private final Supplier<ProjectModel> project;

    @Override
    public String getReference()
    {
        return ScriptReference.getText();
    }

    @Override
    public String write(String name, String language, String content)
    {
        String source = content == null ? "" : content;
        Script script = new Script(isBlank(name) ? "Plugin Script" : name.trim(), languageOf(language, source), source);
        try
        {
            ScriptStore.saveUserScript(script);
        }
        catch (IOException e)
        {
            throw new IllegalStateException("The script could not be saved: " + Failures.describe(e), e);
        }
        EventBus.getInstance().post(new ScriptWrittenEvent(this, script.getName()));
        return script.getName();
    }

    @Override
    public List<ScriptInfo> list()
    {
        return ScriptStore.loadUserScripts().stream().map(script -> new ScriptInfo(script.getName(), script.getLanguage().name().toLowerCase(Locale.ROOT), script.getDescription())).collect(Collectors.toList());
    }

    @Override
    public String read(String name)
    {
        Script script = find(name);
        return script == null ? null : script.getContent();
    }

    @Override
    public RunResult run(String name, String content, String language, String scope, String className, String methodName, String methodDescriptor)
    {
        try
        {
            ProjectModel current = project.get();
            require(current != null, "No project is loaded.");
            Script script = scriptFor(name, content, language);
            ScriptTarget target = targetOf(current, scope, className, methodName, methodDescriptor);
            require(script.getLanguage() != ScriptLanguage.GROOVY || ScriptApproval.isGiven(pluginId, script), "The user did not allow this Groovy script to run.");
            return run(script, target, current);
        }
        catch (IllegalArgumentException e)
        {
            return new RunResult(0, e.getMessage(), true);
        }
    }

    private RunResult run(Script script, ScriptTarget target, ProjectModel current)
    {
        StringBuffer output = new StringBuffer();
        AtomicBoolean failed = new AtomicBoolean();
        ScriptLaunch launch = new ScriptLaunch(script, target, true, this, event ->
        {
            if (event.getKind() == ScriptConsoleEvent.Kind.MESSAGE && output.length() < MOST_OUTPUT)
            {
                output.append(event.getText()).append('\n');
            }
            if (event.getLevel() == LogLevel.ERROR)
            {
                failed.set(true);
            }
            EventBus.getInstance().post(event);
        });
        ScriptOutcome outcome = launch.run(current, LiveAttachService.getInstance().getLive());

        output.setLength(Math.min(output.length(), MOST_OUTPUT));
        return new RunResult(outcome.getChanges(), output + outcome.toString(), failed.get() || outcome.getEnding() != ScriptOutcome.Ending.FINISHED);
    }

    private static Script scriptFor(String name, String content, String language)
    {
        if (!isBlank(name))
        {
            Script saved = find(name);
            require(saved != null, "No saved script named \"" + name + "\".");
            return saved;
        }
        require(!isBlank(content), "Provide a saved script name or inline content to run.");
        return new Script("inline script", languageOf(language, content), content);
    }

    private static ScriptLanguage languageOf(String name, String content)
    {
        if (isBlank(name))
        {
            ScriptLanguage named = Script.languageOf(content);
            return named != null ? named : ScriptLanguage.JSTUDIO;
        }
        ScriptLanguage language = ScriptLanguage.named(name);
        require(language != null, "There is no script language \"" + name + "\"; use jstudio or groovy.");
        return language;
    }

    private static ScriptTarget targetOf(ProjectModel project, String scope, String className, String methodName, String descriptor)
    {
        String wanted = isBlank(scope) ? "all" : scope.trim().toLowerCase(Locale.ROOT);
        require(List.of("all", "class", "method").contains(wanted), "There is no scope \"" + scope + "\"; use all, class or method.");
        if ("all".equals(wanted))
        {
            return ScriptTarget.everything();
        }
        ClassEntryModel type = className == null ? null : project.getClass(className.trim().replace('.', '/'));
        require(type != null, "Class not found: " + className + " (use its full name, such as com/foo/Bar).");
        if ("class".equals(wanted))
        {
            return ScriptTarget.of(type);
        }
        MethodEntryModel method = type.getMethods().stream().filter(each -> each.getName().equals(methodName) && (isBlank(descriptor) || each.getDescriptor().equals(descriptor))).findFirst().orElse(null);
        require(method != null, "Method not found: " + methodName + (descriptor == null ? "" : descriptor) + " in " + className);
        return ScriptTarget.of(method);
    }

    private static Script find(String name)
    {
        return ScriptStore.loadUserScripts().stream().filter(script -> script.getName().equals(name)).findFirst().orElse(null);
    }

    private static void require(boolean condition, String problem)
    {
        if (!condition)
        {
            throw new IllegalArgumentException(problem);
        }
    }

    private static boolean isBlank(String text)
    {
        return text == null || text.isBlank();
    }
}
