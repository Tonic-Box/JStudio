package com.tonic.ui.editor.statistics;

import com.tonic.model.MethodEntryModel;
import com.tonic.simulation.metrics.ComplexityMetrics;
import com.tonic.yabr.analysis.ssa.SSA;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import lombok.Getter;

/** The size of one method and how complex its code is. */
@Getter
public final class MethodStatistics
{

    private final MethodEntryModel method;
    private final CodeAttribute code;
    private final ComplexityMetrics complexity;

    MethodStatistics(MethodEntryModel method)
    {
        this.method = method;
        this.code = method.getMethodEntry().getCodeAttribute();
        this.complexity = code == null ? null : measure(method);
    }

    private static ComplexityMetrics measure(MethodEntryModel method)
    {
        try
        {
            return new ComplexityMetrics(new SSA(method.getMethodEntry().getClassFile().getConstPool()).lift(method.getMethodEntry()));
        }
        catch (RuntimeException unusual)
        {
            return null;
        }
    }

    /** @return the bytes its code takes, 0 without code */
    public int getSize()
    {
        return code == null ? 0 : code.getCode().length;
    }

    /** @return whether it has code that could not be measured */
    public boolean isUnmeasured()
    {
        return code != null && complexity == null;
    }
}
