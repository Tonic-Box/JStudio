package com.tonic.ui.analysis;

import com.tonic.yabr.analysis.pattern.PatternMatcher;
import com.tonic.yabr.analysis.pattern.Patterns;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewInstruction;
import com.tonic.yabr.analysis.ssa.ir.TypeCheckInstruction;

import java.util.Locale;
import java.util.function.Function;

/** What the bytecode search can look for. */
enum BytecodePattern
{

    METHOD_CALLS("Method Calls", Patterns.anyMethodCall(), instruction -> ((InvokeInstruction) instruction).getOwner() + "." + ((InvokeInstruction) instruction).getName()),
    FIELD_ACCESSES("Field Accesses", Patterns.or(Patterns.anyFieldRead(), Patterns.anyFieldWrite()), instruction -> ((FieldAccessInstruction) instruction).getOwner() + "." + ((FieldAccessInstruction) instruction).getName()),
    CLASS_ALLOCATIONS("Class Allocations", Patterns.anyNew(), instruction -> ((NewInstruction) instruction).getClassName()),
    TYPE_CASTS("Type Casts", Patterns.anyCast(), instruction -> ((TypeCheckInstruction) instruction).getTargetType().toString()),
    INSTANCEOF_CHECKS("Instanceof Checks", Patterns.anyInstanceOf(), instruction -> ((TypeCheckInstruction) instruction).getTargetType().toString()),
    NULL_CHECKS("Null Checks", Patterns.nullCheck(), null),
    THROWS("Throws", Patterns.anyThrow(), null);

    private final String displayName;
    private final PatternMatcher matcher;
    /** The name of what an instruction uses, or null where it uses nothing that has one. */
    private final Function<IRInstruction, String> target;

    BytecodePattern(String displayName, PatternMatcher matcher, Function<IRInstruction, String> target)
    {
        this.displayName = displayName;
        this.matcher = matcher;
        this.target = target;
    }

    boolean hasTarget()
    {
        return target != null;
    }

    PatternMatcher containing(String text)
    {
        String wanted = normalized(text);
        if (wanted.isEmpty() || !hasTarget())
        {
            return matcher;
        }
        return (instruction, method, sourceMethod, classFile) -> matcher.matches(instruction, method, sourceMethod, classFile) && normalized(target.apply(instruction)).contains(wanted);
    }

    private static String normalized(String name)
    {
        return name.replace('/', '.').toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString()
    {
        return displayName;
    }
}
