package com.tonic.simulation.listener;

import com.tonic.yabr.analysis.simulation.core.SimulationState;
import com.tonic.yabr.analysis.simulation.listener.AbstractListener;
import com.tonic.yabr.analysis.simulation.state.SimValue;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.value.Value;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A simulation listener that records String-returning calls whose result is a non-empty constant, as likely string decryptions. */
public class StringDecryptionListener extends AbstractListener
{

    private final List<DecryptionResult> decryptionResults = new ArrayList<>();
    private InvokeInstruction pendingInvoke;
    private String pendingArgsString;

    @Override
    public void onSimulationStart(IRMethod method)
    {
        super.onSimulationStart(method);
        decryptionResults.clear();
        pendingInvoke = null;
        pendingArgsString = null;
    }

    @Override
    public void onBeforeInstruction(IRInstruction instr, SimulationState state)
    {
        if (instr instanceof InvokeInstruction)
        {
            InvokeInstruction invoke = (InvokeInstruction) instr;
            if (returnsString(invoke))
            {
                pendingInvoke = invoke;
                pendingArgsString = captureArguments(invoke, state);
            }
        }
    }

    @Override
    public void onAfterInstruction(IRInstruction instr, SimulationState before, SimulationState after)
    {
        if (pendingInvoke == null || after == null || instr != pendingInvoke)
        {
            pendingInvoke = null;
            pendingArgsString = null;
            return;
        }

        SimValue returned = after.getResult();
        Object constantValue = returned != null ? returned.getConstantValue() : null;
        if (constantValue instanceof String && !((String) constantValue).isEmpty())
        {
            decryptionResults.add(new DecryptionResult(pendingInvoke, (String) constantValue, pendingArgsString, formatMethodRef(pendingInvoke)));
        }

        pendingInvoke = null;
        pendingArgsString = null;
    }

    private boolean returnsString(InvokeInstruction invoke)
    {
        String desc = invoke.getDescriptor();
        return desc != null && desc.endsWith(")Ljava/lang/String;");
    }

    private String captureArguments(InvokeInstruction invoke, SimulationState state)
    {
        List<Value> args = invoke.getMethodArguments();
        if (args.isEmpty())
        {
            return "";
        }

        StringBuilder sb = new StringBuilder();
        List<SimValue> operands = state.getOperands();
        int firstArgument = operands.size() - args.size();

        for (int i = 0; i < args.size(); i++)
        {
            if (i > 0) sb.append(", ");

            Object constVal = operands.get(firstArgument + i).getConstantValue();
            if (constVal instanceof byte[])
            {
                sb.append(formatByteArray((byte[]) constVal));
            }
            else if (constVal instanceof char[])
            {
                sb.append(formatCharArray((char[]) constVal));
            }
            else if (constVal instanceof String)
            {
                sb.append("\"").append(constVal).append("\"");
            }
            else
            {
                sb.append(constVal != null ? constVal : args.get(i));
            }
        }

        return sb.toString();
    }

    private String formatByteArray(byte[] bytes)
    {
        if (bytes.length <= 20)
        {
            StringBuilder sb = new StringBuilder("byte[]{");
            for (int i = 0; i < bytes.length; i++)
            {
                if (i > 0) sb.append(", ");
                sb.append(bytes[i] & 0xFF);
            }
            sb.append("}");
            return sb.toString();
        }
        return "byte[" + bytes.length + "]";
    }

    private String formatCharArray(char[] chars)
    {
        if (chars.length <= 20)
        {
            return "char[]{\"" + new String(chars) + "\"}";
        }
        return "char[" + chars.length + "]";
    }

    private String formatMethodRef(InvokeInstruction invoke)
    {
        String owner = invoke.getOwner();
        int lastSlash = owner.lastIndexOf('/');
        String simpleName = lastSlash >= 0 ? owner.substring(lastSlash + 1) : owner;
        return simpleName + "." + invoke.getName();
    }

    /**
     * Lists the decryptions recorded in the last simulation.
     *
     * @return the decryption results, unmodifiable
     */
    public List<DecryptionResult> getDecryptionResults()
    {
        return Collections.unmodifiableList(decryptionResults);
    }

    /**
     * Counts the decryptions recorded in the last simulation.
     *
     * @return the number of decryption results
     */
    public int getDecryptedCount()
    {
        return decryptionResults.size();
    }

    /** One decrypted string: the call that produced it, its value, and its constant arguments. */
    @Getter
    public static class DecryptionResult
    {
        private final InvokeInstruction instruction;
        private final String decryptedValue;
        private final String encryptedInput;
        private final String methodUsed;

        /**
         * Creates a decryption result.
         *
         * @param instruction the call that returned the string
         * @param decryptedValue the constant string it returned
         * @param encryptedInput the call's arguments rendered as text
         * @param methodUsed the called method as SimpleOwner.name
         */
        public DecryptionResult(InvokeInstruction instruction, String decryptedValue, String encryptedInput, String methodUsed)
        {
            this.instruction = instruction;
            this.decryptedValue = decryptedValue;
            this.encryptedInput = encryptedInput;
            this.methodUsed = methodUsed;
        }

        /**
         * Returns the id of the IR block holding the call.
         *
         * @return the block id, or -1 if the instruction or its block is missing
         */
        public int getBlockId()
        {
            if (instruction != null && instruction.getBlock() != null)
            {
                return instruction.getBlock().getId();
            }
            return -1;
        }

        @Override
        public String toString()
        {
            return "DecryptionResult[value=\"" + decryptedValue +
                    "\", input=" + encryptedInput +
                    ", method=" + methodUsed + "]";
        }
    }
}
