package com.tonic.ui.editor.statistics;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InstructionFactory;
import lombok.Getter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The size, shape and complexity of one class. */
@Getter
public final class ClassStatistics
{

    private final int fieldCount;
    private final List<MethodStatistics> methods = new ArrayList<>();
    private final Map<OpcodeCategory, Integer> opcodes = new EnumMap<>(OpcodeCategory.class);

    /**
     * Counts and measures a class; takes a while for a large one.
     *
     * @param classEntry the class
     */
    public ClassStatistics(ClassEntryModel classEntry)
    {
        this.fieldCount = classEntry.getFields().size();
        for (MethodEntryModel method : classEntry.getMethods())
        {
            MethodStatistics statistics = new MethodStatistics(method);
            methods.add(statistics);
            if (statistics.getCode() != null)
            {
                count(InstructionFactory.parse(statistics.getCode().getCode(), classEntry.getClassFile().getConstPool()));
            }
        }
        methods.sort(Comparator.comparingInt(MethodStatistics::getSize).reversed());
    }

    private void count(List<Instruction> instructions)
    {
        for (Instruction instruction : instructions)
        {
            opcodes.merge(OpcodeCategory.of(instruction.getOpcode() & 0xff), 1, Integer::sum);
        }
    }

    /** @return the bytes the code of all methods takes */
    public int getSize()
    {
        return methods.stream().mapToInt(MethodStatistics::getSize).sum();
    }

    /** @return the average cyclomatic complexity of the methods that could be measured, 0 without any */
    public double getAverageComplexity()
    {
        return methods.stream().filter(method -> method.getComplexity() != null).mapToInt(method -> method.getComplexity().getCyclomaticComplexity()).average().orElse(0);
    }

    /**
     * Counts the methods of a range of complexity.
     *
     * @param least the least cyclomatic complexity
     * @param most the greatest
     * @return the number of methods
     */
    public int countComplexity(int least, int most)
    {
        return (int) methods.stream().filter(method -> method.getComplexity() != null).mapToInt(method -> method.getComplexity().getCyclomaticComplexity()).filter(complexity -> complexity >= least && complexity <= most).count();
    }
}
