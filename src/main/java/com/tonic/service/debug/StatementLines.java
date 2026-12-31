package com.tonic.service.debug;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.frame.Frame;
import com.tonic.yabr.analysis.frame.FrameException;
import com.tonic.yabr.analysis.frame.FrameGenerator;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.util.Opcode;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.OptionalInt;

/** Which source line each instruction of a method works for. The decompiler ties a line to the last instruction of its statement; this finds the instructions that lead up to it. */
public final class StatementLines
{
    private final NavigableMap<Integer, Integer> lineOfEnd;
    private final List<Instruction> instructions;
    private final Map<Integer, Integer> indexOfOffset = new HashMap<>();
    /** The instructions from which the program always reaches the end of the statement they are in front of. */
    private final BitSet settled = new BitSet();
    private final BitSet emptyStack = new BitSet();

    /**
     * Divides the code of a method into statements.
     *
     * @param method the method
     * @param lineOfEnd the source line of the last instruction of each statement, by bytecode offset
     */
    public StatementLines(MethodEntry method, NavigableMap<Integer, Integer> lineOfEnd)
    {
        CodeWriter code = new CodeWriter(method);
        this.lineOfEnd = lineOfEnd;
        this.instructions = List.copyOf(code.getInstructionList());
        for (int i = 0; i < instructions.size(); i++)
        {
            indexOfOffset.put(instructions.get(i).getOffset(), i);
        }
        findSettled();
        findEmptyStacks(method, code);
    }

    private void findSettled()
    {
        int first = 0;
        for (int end : lineOfEnd.keySet())
        {
            Integer last = indexOfOffset.get(end);
            if (last != null && last >= first)
            {
                settle(first, last);
                first = last + 1;
            }
        }
    }

    private void settle(int first, int last)
    {
        settled.set(first, last + 1);
        boolean changed = true;
        while (changed)
        {
            changed = false;
            for (int i = last - 1; i >= first; i--)
            {
                if (settled.get(i) && !staysSettled(i, first, last))
                {
                    settled.clear(i);
                    changed = true;
                }
            }
        }
    }

    private boolean staysSettled(int index, int first, int last)
    {
        List<Integer> next = successors(index);
        return !next.isEmpty() && next.stream().allMatch(target -> target >= first && target <= last && settled.get(target));
    }

    private List<Integer> successors(int index)
    {
        Instruction instruction = instructions.get(index);
        List<Integer> next = new ArrayList<>();
        if (Opcode.fromCode(instruction.getOpcode()).fallsThrough() && index + 1 < instructions.size())
        {
            next.add(index + 1);
        }
        int[] targets = instruction.getJumpTargets();
        if (targets != null)
        {
            for (int target : targets)
            {
                next.add(indexOfOffset.getOrDefault(target, instructions.size()));
            }
        }
        return next;
    }

    private void findEmptyStacks(MethodEntry method, CodeWriter code)
    {
        try
        {
            List<Frame> frames = FrameGenerator.framesBefore(method, instructions, code.getExceptionTable());
            for (int i = 0; i < instructions.size(); i++)
            {
                emptyStack.set(i, frames.get(i) != null && frames.get(i).getStackSize() == 0);
            }
        }
        catch (FrameException e)
        {
            emptyStack.set(0, instructions.size());
        }
    }

    /**
     * Finds the line an instruction works for.
     *
     * @param offset the bytecode offset of the instruction
     * @return the source line, or -1 when the method has no lines
     */
    public int lineAt(int offset)
    {
        BitSet seen = new BitSet();
        Integer index = indexOfOffset.get(offset);
        while (index != null && index < instructions.size() && !settled.get(index) && !seen.get(index))
        {
            seen.set(index);
            List<Integer> next = successors(index);
            index = next.size() == 1 ? next.get(0) : null;
        }
        if (index != null && index < instructions.size() && settled.get(index))
        {
            return lineOfEnd.ceilingEntry(instructions.get(index).getOffset()).getValue();
        }
        Map.Entry<Integer, Integer> before = lineOfEnd.floorEntry(offset);
        Map.Entry<Integer, Integer> nearest = before != null ? before : lineOfEnd.firstEntry();
        return nearest == null ? -1 : nearest.getValue();
    }

    /**
     * Tells instructions of a statement from the jumps between statements.
     *
     * @param offset the bytecode offset of the instruction
     * @return true if the program goes on to finish the statement of the line
     */
    public boolean isInStatement(int offset)
    {
        Integer index = indexOfOffset.get(offset);
        return index != null && settled.get(index);
    }

    /**
     * Finds where the first statement on a line starts.
     *
     * @param line the source line
     * @return the bytecode offset of its first instruction, or empty when no code belongs to the line
     */
    public OptionalInt startOf(int line)
    {
        int first = 0;
        for (Map.Entry<Integer, Integer> end : lineOfEnd.entrySet())
        {
            Integer last = indexOfOffset.get(end.getKey());
            if (last == null)
            {
                continue;
            }
            if (end.getValue() == line)
            {
                return OptionalInt.of(instructions.get(startBetween(first, last)).getOffset());
            }
            first = last + 1;
        }
        return OptionalInt.empty();
    }

    private int startBetween(int first, int last)
    {
        for (int i = first; i < last; i++)
        {
            if (settled.get(i) && emptyStack.get(i))
            {
                return i;
            }
        }
        return last;
    }
}
