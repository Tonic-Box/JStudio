package com.tonic.script.bridge;

import com.tonic.model.ProjectModel;
import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.simulation.core.SimulationContext;
import com.tonic.yabr.analysis.simulation.core.SimulationEngine;
import com.tonic.yabr.analysis.simulation.core.SimulationState;
import com.tonic.yabr.analysis.simulation.listener.SimulationListener;
import com.tonic.yabr.analysis.simulation.state.SimValue;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.BranchInstruction;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/** Works out for scripts what a method computes, for all its runs at once and without running it. Scripts then go through the instructions some run can reach. */
public final class SimulationBridge extends AbstractBridge
{

    private static final Map<String, Predicate<IRInstruction>> EVENTS = new LinkedHashMap<>();

    static
    {
        EVENTS.put("onInstruction", instruction -> true);
        EVENTS.put("onInvoke", InvokeInstruction.class::isInstance);
        EVENTS.put("onFieldRead", instruction -> instruction instanceof FieldAccessInstruction && ((FieldAccessInstruction) instruction).isLoad());
        EVENTS.put("onFieldWrite", instruction -> instruction instanceof FieldAccessInstruction && ((FieldAccessInstruction) instruction).isStore());
        EVENTS.put("onBranch", BranchInstruction.class::isInstance);
    }

    private final ProjectModel project;
    private final ProjectReferences references;
    private final Map<String, List<ScriptFunction>> handlers = new HashMap<>();
    private IRMethod method;
    private List<Step> steps = List.of();
    private int position;
    private boolean stopped;

    /**
     * Creates the bridge.
     *
     * @param project the project
     */
    public SimulationBridge(ProjectModel project)
    {
        super("simulation");
        this.project = project;
        this.references = new ProjectReferences(project);
    }

    private static final class Step
    {

        private final IRInstruction instruction;
        private final int index;
        private final SimValue value;
        private final Boolean outcome;

        private Step(IRInstruction instruction, int index, SimValue value, Boolean outcome)
        {
            this.instruction = instruction;
            this.index = index;
            this.value = value;
            this.outcome = outcome;
        }

        private ScriptObject wrap()
        {
            ScriptObject object = IrNodes.wrap(instruction).value("instrIndex", index).value("known", valueOf(value));
            if (instruction instanceof BranchInstruction)
            {
                object.value("taken", outcome);
            }
            return object;
        }
    }

    private static final class Recorder implements SimulationListener
    {

        private final List<Step> steps = new ArrayList<>();
        private Boolean outcome;

        @Override
        public void onBranch(BranchInstruction branch, Boolean taken, SimulationState state)
        {
            outcome = taken;
        }

        @Override
        public void onAfterInstruction(IRInstruction instruction, SimulationState before, SimulationState after)
        {
            steps.add(new Step(instruction, before.getInstructionIndex(), after == null || instruction.getResult() == null ? null : after.getResult(), outcome));
            outcome = null;
        }
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        object.function("load", this::load);
        object.function("run", this::run);
        object.function("step", this::step);
        object.function("stop", () ->
        {
            stopped = true;
            return null;
        });
        object.function("reset", () ->
        {
            position = 0;
            return null;
        });
        for (String event : EVENTS.keySet())
        {
            object.function(event, handler ->
            {
                handlers.computeIfAbsent(event, k -> new ArrayList<>()).add(handler.asFunction());
                return null;
            });
        }
        object.function("clearCallbacks", () ->
        {
            handlers.clear();
            return null;
        });
        object.function("getState", this::getState);
        object.function("getBlocks", () -> method().getBlocks().stream().map(IrNodes::wrap).collect(Collectors.toList()));
        object.function("getCurrentBlock", () -> position < steps.size() ? IrNodes.wrap(steps.get(position).instruction.getBlock()).value("currentIndex", steps.get(position).index) : null);
        object.function("getCurrentInstruction", () -> position < steps.size() ? steps.get(position).wrap() : null);
        object.function("trace", () -> method() == null ? null : steps.stream().map(step -> new ScriptObject().value("blockId", step.instruction.getBlock().getId()).value("instrIndex", step.index).value("instruction", step.wrap())).collect(Collectors.toList()));
    }

    private IRMethod method()
    {
        if (method == null)
        {
            throw new ScriptException("Call simulation.load with a method first");
        }
        return method;
    }

    private boolean load(ScriptValue wanted)
    {
        method = references.lift(wanted);
        Recorder recorder = new Recorder();
        new SimulationEngine(SimulationContext.defaults().withClassPool(project.getClassPool())).addListener(recorder).simulate(method);
        steps = recorder.steps;
        position = 0;
        return true;
    }

    private int run()
    {
        method();
        stopped = false;
        int start = position;
        while (!stopped && step())
        {
            continue;
        }
        return position - start;
    }

    private boolean step()
    {
        method();
        if (position == steps.size())
        {
            return false;
        }

        Step step = steps.get(position);
        ScriptObject shown = step.wrap();
        EVENTS.forEach((event, wanted) ->
        {
            for (ScriptFunction handler : wanted.test(step.instruction) ? List.copyOf(handlers.getOrDefault(event, List.of())) : List.<ScriptFunction>of())
            {
                ScriptValue goOn = handler.callWith(shown);
                stopped |= goOn.isBoolean() && !goOn.asBoolean();
            }
        });
        position++;
        return true;
    }

    private Map<String, Object> getState()
    {
        Map<String, Object> state = new LinkedHashMap<>();
        steps.stream().limit(position).filter(step -> step.instruction.getResult() != null).forEach(step -> state.put(step.instruction.getResult().getName(), valueOf(step.value)));
        return state;
    }

    private static Object valueOf(SimValue value)
    {
        if (value == null || value.isDefinitelyNull())
        {
            return null;
        }
        if (value.isConstant())
        {
            Object constant = value.getConstantValue();
            return constant instanceof Number || constant instanceof Boolean ? constant : String.valueOf(constant);
        }
        return "unknown";
    }
}
