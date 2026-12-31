package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptConsole;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.util.Failures;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Lets scripts run named stages one after another and see how each went. */
public final class PipelineBridge extends AbstractBridge
{

    private final ScriptConsole console;
    private final List<Stage> stages = new ArrayList<>();
    private ScriptValue object;
    private ScriptValue context = ScriptValue.of(new ScriptObject());
    private boolean stopsOnError = true;

    /**
     * Creates the bridge.
     *
     * @param console where failed stages are reported
     */
    public PipelineBridge(ScriptConsole console)
    {
        super("pipeline");
        this.console = console;
    }

    private enum Status
    {
        PENDING, RUNNING, COMPLETED, FAILED, SKIPPED
    }

    private static final class Stage
    {

        private final String name;
        private final ScriptFunction work;
        private Status status = Status.PENDING;
        private ScriptValue result = ScriptValue.NULL;
        private String error;
        private long milliseconds;

        private Stage(String name, ScriptFunction work)
        {
            this.name = name;
            this.work = work;
        }
    }

    @Override
    protected void addMembers(ScriptObject members)
    {
        object = ScriptValue.of(members);
        members.function("create", () -> new PipelineBridge(console).createObject());
        members.function("stage", (name, work) ->
        {
            stages.add(new Stage(name.asString(), work.asFunction()));
            return object;
        });
        members.function("run", this::run);
        members.function("clear", () ->
        {
            stages.clear();
            return object;
        });
        members.function("setStopOnError", stops ->
        {
            stopsOnError = stops.asBoolean();
            return object;
        });
        members.function("setContext", value ->
        {
            context = value;
            return object;
        });
        members.function("getContext", () -> context);
        members.function("getStages", () -> IntStream.range(0, stages.size()).mapToObj(this::describe).collect(Collectors.toList()));
        members.function("getResults", this::getResults);
        members.function("getStatus", this::getStatus);
        members.function("getTotalTime", this::getTotalTime);
    }

    private ScriptValue run()
    {
        stages.forEach(stage -> stage.status = Status.PENDING);
        ScriptValue last = ScriptValue.NULL;
        for (Stage stage : stages)
        {
            if (stopsOnError && stages.stream().anyMatch(earlier -> earlier.status == Status.FAILED))
            {
                stage.status = Status.SKIPPED;
            }
            else if (succeeds(stage))
            {
                last = stage.result;
            }
        }
        return last;
    }

    private boolean succeeds(Stage stage)
    {
        long start = System.nanoTime();
        stage.status = Status.RUNNING;
        stage.error = null;
        try
        {
            stage.result = stage.work.callWith(context);
            stage.status = Status.COMPLETED;
        }
        catch (CancellationException e)
        {
            throw e;
        }
        catch (RuntimeException e)
        {
            stage.status = Status.FAILED;
            stage.error = Failures.describe(e);
            console.error("The stage '" + stage.name + "' failed: " + stage.error);
        }
        stage.milliseconds = (System.nanoTime() - start) / 1_000_000;
        return stage.status == Status.COMPLETED;
    }

    private ScriptObject describe(int index)
    {
        Stage stage = stages.get(index);
        return new ScriptObject().value("index", index).value("name", stage.name).value("status", stage.status.name()).value("executionTimeMs", stage.milliseconds).value("error", stage.error);
    }

    private ScriptObject getResults()
    {
        ScriptObject results = new ScriptObject();
        stages.stream().filter(stage -> stage.status == Status.COMPLETED).forEach(stage -> results.value(stage.name, stage.result));
        return results;
    }

    private long getTotalTime()
    {
        return stages.stream().mapToLong(stage -> stage.milliseconds).sum();
    }

    private long count(Status status)
    {
        return stages.stream().filter(stage -> stage.status == status).count();
    }

    private ScriptObject getStatus()
    {
        ScriptObject status = new ScriptObject().value("totalStages", stages.size()).value("totalTimeMs", getTotalTime());
        Arrays.stream(Status.values()).forEach(each -> status.value(each.name().toLowerCase(), count(each)));
        Status overall = count(Status.FAILED) > 0 ? Status.FAILED : count(Status.RUNNING) > 0 ? Status.RUNNING : count(Status.PENDING) > 0 ? Status.PENDING : Status.COMPLETED;
        return status.value("status", overall.name());
    }
}
