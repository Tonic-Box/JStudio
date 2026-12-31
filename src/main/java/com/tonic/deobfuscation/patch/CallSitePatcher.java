package com.tonic.deobfuscation.patch;

import com.tonic.deobfuscation.CallSites;
import com.tonic.deobfuscation.model.DeobfuscationResult;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.builder.CodeBuilder;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Puts decrypted strings in the place of the decryptor calls that return them. */
public final class CallSitePatcher
{

    private static final int FIRST_PUSH = 1;
    private static final int LAST_PUSH = 45;

    private CallSitePatcher()
    {
    }

    /**
     * Replaces the calls of all results that can be applied and marks these as applied. What only loads the arguments of a call goes with it, everything else that led to them stays.
     *
     * @param results the results
     * @return how many calls were replaced
     * @throws IllegalStateException if a method was changed since its calls were found, in which case none of its calls is replaced
     */
    public static int apply(List<DeobfuscationResult> results)
    {
        Map<MethodEntry, List<DeobfuscationResult>> byCaller = results.stream().filter(result -> result.isApplicable() && !result.isApplied()).collect(Collectors.groupingBy(result -> result.getCallSite().getCaller(), LinkedHashMap::new, Collectors.toList()));
        byCaller.keySet().forEach(caller -> requireUnchanged(caller, byCaller.get(caller)));

        int replaced = 0;
        for (Map.Entry<MethodEntry, List<DeobfuscationResult>> inMethod : byCaller.entrySet())
        {
            CodeWriter code = new CodeWriter(inMethod.getKey());
            Map<Integer, Instruction> calls = code.getInstructionList().stream().collect(Collectors.toMap(Instruction::getOffset, call -> call));
            inMethod.getValue().forEach(result -> replace(code, calls.get(result.getCallSite().getOffset()), result));
            code.write();
            inMethod.getValue().forEach(result -> result.setApplied(true));
            replaced += inMethod.getValue().size();
        }
        return replaced;
    }

    private static void requireUnchanged(MethodEntry caller, List<DeobfuscationResult> results)
    {
        if (!results.stream().map(DeobfuscationResult::getCallSite).allMatch(CallSites.CallSite::isCurrent))
        {
            throw new IllegalStateException(caller.getName() + caller.getDesc() + " was changed since its strings were decrypted. Decrypt them again first.");
        }
    }

    private static void replace(CodeWriter code, Instruction call, DeobfuscationResult result)
    {
        List<String> parameters = DescriptorParser.parameterDescriptors(result.getDecryptorUsed().getDesc());
        List<Instruction> pushes = argumentsOf(code, call, parameters.size());
        CodeBuilder replacement = CodeBuilder.detached();
        if (pushes.isEmpty())
        {
            Collections.reverse(parameters);
            parameters.forEach(parameter -> replacement.pop(TypeDescriptor.parse(parameter)));
        }
        code.replaceInstruction(call, replacement.ldc(result.getDecryptedValue()).assemble(result.getCallSite().getCaller().getClassFile()));
        code.removeInstructions(pushes);
    }

    /** The instructions that do nothing but load the arguments, or none when there are others among them or jumps go to them. */
    private static List<Instruction> argumentsOf(CodeWriter code, Instruction call, int count)
    {
        int end = code.getInstructionList().indexOf(call);
        if (count > end)
        {
            return List.of();
        }
        List<Instruction> pushes = List.copyOf(code.getInstructionList().subList(end - count, end));
        boolean onlyLoads = pushes.stream().allMatch(push -> push.getOpcode() >= FIRST_PUSH && push.getOpcode() <= LAST_PUSH);
        boolean entered = code.getBranchTargets().values().stream().flatMap(List::stream).anyMatch(target -> target == call || pushes.contains(target));
        return onlyLoads && !entered ? pushes : List.of();
    }
}
