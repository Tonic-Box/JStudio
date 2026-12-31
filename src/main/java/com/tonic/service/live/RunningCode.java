package com.tonic.service.live;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.parser.MethodEntry;

/** Compares methods with the bytecode a JVM gives for what it runs. The JVM may number constants in its own way. */
public final class RunningCode
{
    private RunningCode()
    {
    }

    /**
     * Tells whether a JVM runs a method as it is.
     *
     * @param method the method
     * @param running the bytecode in the JVM, which is empty for a method without code
     * @return true if both have the same instructions
     */
    public static boolean is(MethodEntry method, byte[] running)
    {
        if (method.getCodeAttribute() == null)
        {
            return running.length == 0;
        }
        if (method.getCodeAttribute().getCode().length != running.length)
        {
            return false;
        }
        for (Instruction instruction : new CodeWriter(method).getInstructionList())
        {
            if ((running[instruction.getOffset()] & 0xFF) != instruction.getOpcode())
            {
                return false;
            }
        }
        return true;
    }
}
