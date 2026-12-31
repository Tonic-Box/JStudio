package com.tonic.simulation;

import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.simulation.listener.OpaquePredicateListener;
import com.tonic.simulation.listener.StringDecryptionListener;
import com.tonic.simulation.listener.TaintTrackingListener;
import com.tonic.simulation.model.DeadCodeBlock;
import com.tonic.simulation.model.DecryptedString;
import com.tonic.simulation.model.OpaquePredicate;
import com.tonic.simulation.model.SimulationFinding;
import com.tonic.simulation.model.TaintFlow;
import com.tonic.yabr.analysis.simulation.core.SimulationContext;
import com.tonic.yabr.analysis.simulation.core.SimulationEngine;
import com.tonic.yabr.analysis.simulation.listener.ControlFlowListener;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.analysis.ssa.cfg.ExceptionHandler;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.parser.MethodEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Simulates methods with YABR's engine to find opaque predicates, dead code, decrypted strings and taint flows. */
public final class SimulationService
{

    private SimulationService()
    {
    }

    /**
     * Simulates a method.
     *
     * @param project the project the method is in
     * @param method the method
     * @return what was found, empty for a method without code
     */
    public static List<SimulationFinding> analyze(ProjectModel project, MethodEntryModel method)
    {
        MethodEntry entry = method.getMethodEntry();
        if (entry.getCodeAttribute() == null)
        {
            return List.of();
        }

        IRMethod body = new SSA(entry.getClassFile().getConstPool()).lift(entry);
        ControlFlowListener controlFlow = new ControlFlowListener(true);
        OpaquePredicateListener predicates = new OpaquePredicateListener();
        StringDecryptionListener strings = new StringDecryptionListener();
        TaintTrackingListener taints = new TaintTrackingListener();
        SimulationEngine engine = new SimulationEngine(SimulationContext.defaults().withClassPool(project.getClassPool()));
        engine.addListener(controlFlow);
        engine.addListener(predicates);
        engine.addListener(strings);
        engine.addListener(taints);
        engine.simulate(body);

        String className = method.getOwner().getClassName();
        String name = entry.getName();
        String descriptor = entry.getDesc();
        List<SimulationFinding> findings = new ArrayList<>();
        for (OpaquePredicateListener.BranchAnalysis branch : predicates.getAnalyzedBranches())
        {
            if (branch.isOpaque())
            {
                findings.add(new OpaquePredicate(className, name, descriptor, branch.getInstruction(), branch.isAlwaysTrue()));
            }
        }

        Set<IRBlock> handlers = body.getBlocks().stream().flatMap(block -> block.getExceptionHandlers().stream()).map(ExceptionHandler::getHandlerBlock).collect(Collectors.toSet());
        for (IRBlock block : body.getBlocks())
        {
            if (!controlFlow.wasVisited(block))
            {
                findings.add(new DeadCodeBlock(className, name, descriptor, block, handlers.contains(block)));
            }
        }

        for (StringDecryptionListener.DecryptionResult string : strings.getDecryptionResults())
        {
            findings.add(new DecryptedString(className, name, descriptor, string.getInstruction(), string.getDecryptedValue(), string.getEncryptedInput(), string.getMethodUsed()));
        }
        for (TaintTrackingListener.TaintFlowResult flow : taints.getTaintFlows())
        {
            findings.add(new TaintFlow(className, name, descriptor, flow.getSinkInstruction(), flow.getSourceDescription(), flow.getSinkDescription(), flow.getFlowPath(), flow.getCategory()));
        }
        return findings;
    }
}
