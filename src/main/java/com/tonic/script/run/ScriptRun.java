package com.tonic.script.run;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.PluginContext;
import com.tonic.plugin.context.MapPluginConfig;
import com.tonic.plugin.context.PluginContextImpl;
import com.tonic.plugin.context.PluginLoggerImpl;
import com.tonic.script.bridge.ScriptHelpers;
import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.store.ScriptStore;
import com.tonic.service.LogLevel;
import com.tonic.service.ProjectEdits;
import com.tonic.service.ProjectService;
import com.tonic.model.Snapshot;
import com.tonic.service.live.LiveProject;
import com.tonic.yabr.parser.ClassFile;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import lombok.Builder;
import lombok.NonNull;

/** One run of a script: the script once, then its handlers for the target, as one edit of the project. A run that fails or is stopped changes no code through its handlers. */
public final class ScriptRun
{

    private static final long STACK_BYTES = 32L << 20;
    private static final int SHOWN_FINDINGS = 200;

    private final ScriptProgram program;
    private final ScriptTarget target;
    private final ProjectModel project;
    private final LiveProject live;
    private final ScriptConsole console;
    private final ProjectService.ProgressCallback progress;
    private final PluginContext context;
    private final boolean showsPluginFindings;
    private final boolean confined;
    private volatile boolean stopped;
    private Thread interruptible;

    /**
     * Prepares a run.
     *
     * @param program the script
     * @param target the code its handlers are called for, or null for the whole project
     * @param project the project
     * @param live the attached program, or null for none
     * @param console where messages go
     * @param progress told which class the handlers have come to, or null
     * @param pluginContext the interfaces of the plugin the script is, or null when it is none
     * @param confined whether the helpers write files only below the export directory, for scripts the user has not seen
     */
    @Builder
    private ScriptRun(@NonNull ScriptProgram program, ScriptTarget target, @NonNull ProjectModel project, LiveProject live, @NonNull ScriptConsole console, ProjectService.ProgressCallback progress, PluginContext pluginContext, boolean confined)
    {
        this.program = program;
        this.target = target != null ? target : ScriptTarget.everything();
        this.project = project;
        this.live = live;
        this.console = console;
        this.progress = progress != null ? progress : ProjectService.ProgressCallback.NONE;
        this.context = pluginContext != null ? pluginContext : contextFor(project, console);
        this.showsPluginFindings = pluginContext == null;
        this.confined = confined;
    }

    private static PluginContext contextFor(ProjectModel project, ScriptConsole console)
    {
        PluginLoggerImpl logger = new PluginLoggerImpl("script", (level, message) ->
        {
            if (level == LogLevel.ERROR)
            {
                console.error(message);
            }
            else if (level == LogLevel.WARN)
            {
                console.warn(message);
            }
            else
            {
                console.info(message);
            }
        }, false);
        return new PluginContextImpl("script", () -> project, logger, MapPluginConfig.load("script", Map.of()), ScriptStore.getUserDirectory().resolve("export").toFile());
    }

    /** Asks the run to stop. It ends at the next step of the script or the next method, whichever comes first. */
    public synchronized void stop()
    {
        stopped = true;
        if (interruptible != null)
        {
            interruptible.interrupt();
        }
    }

    /**
     * Runs the script and waits for its end.
     *
     * @return how it ended
     */
    public ScriptOutcome run()
    {
        if (project.getEditLock().isHeldByCurrentThread())
        {
            return runHere();
        }
        FutureTask<ScriptOutcome> run = new FutureTask<>(this::runHere);
        Thread thread = new Thread(null, run, "script", STACK_BYTES);
        thread.setDaemon(true);
        thread.start();
        return await(run);
    }

    private ScriptOutcome await(FutureTask<ScriptOutcome> run)
    {
        boolean interrupted = false;
        try
        {
            while (true)
            {
                try
                {
                    return run.get();
                }
                catch (InterruptedException e)
                {
                    interrupted = true;
                    stop();
                }
                catch (ExecutionException e)
                {
                    throw new IllegalStateException(e.getCause());
                }
            }
        }
        finally
        {
            if (interrupted)
            {
                Thread.currentThread().interrupt();
            }
        }
    }

    private ScriptOutcome runHere()
    {
        ScriptHelpers helpers = new ScriptHelpers(project, live, console, context.getExportDir(), confined);
        try
        {
            return ProjectEdits.apply(this, project, "Run script", Snapshot.Trigger.SCRIPT, edited -> run(helpers));
        }
        catch (CancellationException e)
        {
            return ScriptOutcome.stopped();
        }
        catch (Exception | StackOverflowError | LinkageError | AssertionError e)
        {
            return stopped ? ScriptOutcome.stopped() : ScriptOutcome.failed(program.explain(e));
        }
    }

    private ScriptOutcome run(ScriptHelpers helpers) throws IOException
    {
        ScriptTransforms transforms = new ScriptTransforms(helpers, console, this::checkpoint);
        Map<ClassEntryModel, ClassFile> changed = new LinkedHashMap<>();
        setInterruptible(Thread.currentThread());
        try
        {
            checkpoint();
            workOnTarget(helpers);
            program.run(helpers, console, context, this::checkpoint);
            if (helpers.hasHandlers())
            {
                applyHandlers(transforms, changed);
            }
            helpers.end();
        }
        finally
        {
            setInterruptible(null);
            showFindings(helpers);
        }

        changed.forEach((entry, copy) ->
        {
            entry.getClassFile().getClassPool().put(copy);
            entry.updateClassFile(copy);
        });
        return ScriptOutcome.finished(transforms.getChanges(), changed.size(), transforms.getRefusals());
    }

    private void workOnTarget(ScriptHelpers helpers)
    {
        List<ClassEntryModel> classes = target.classesIn(project);
        MethodEntryModel method = target.methodIn(project);
        if (target.isOneClass())
        {
            helpers.workOn(classes.get(0).getClassFile(), method == null ? null : method.getName(), method == null ? null : method.getDescriptor());
        }
    }

    private void applyHandlers(ScriptTransforms transforms, Map<ClassEntryModel, ClassFile> changed) throws IOException
    {
        List<ClassEntryModel> classes = target.classesIn(project);
        MethodEntryModel method = target.methodIn(project);
        for (int index = 0; index < classes.size(); index++)
        {
            checkpoint();
            ClassEntryModel entry = classes.get(index);
            progress.onProgress(index + 1, classes.size(), entry.getClassName());
            ClassFile result = transforms.applyTo(entry.getClassFile(), method);
            if (result != entry.getClassFile())
            {
                changed.put(entry, result);
            }
        }
    }

    private void checkpoint()
    {
        if (stopped)
        {
            throw new CancellationException("stopped");
        }
    }

    private synchronized void setInterruptible(Thread thread)
    {
        interruptible = thread;
        if (thread == null)
        {
            Thread.interrupted();
        }
    }

    private void showFindings(ScriptHelpers helpers)
    {
        int count = helpers.getResults().getFindings().size();
        if (count > 0)
        {
            console.info("Findings: " + count + (count > SHOWN_FINDINGS ? ", the first " + SHOWN_FINDINGS + " of them" : "") + "\n" + helpers.getResults().toTable(SHOWN_FINDINGS));
        }
        if (showsPluginFindings)
        {
            context.getResults().getFindings().forEach(finding -> console.info(finding.toString()));
        }
    }
}
