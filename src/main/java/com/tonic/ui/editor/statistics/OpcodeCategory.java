package com.tonic.ui.editor.statistics;

import lombok.Getter;

import java.util.function.IntPredicate;

/** The groups that instructions are counted in. */
@Getter
public enum OpcodeCategory
{
    INVOKE("Invoke", opcode -> opcode >= 0xb6 && opcode <= 0xba),
    LOAD("Load", opcode -> opcode >= 0x15 && opcode <= 0x2d),
    STORE("Store", opcode -> opcode >= 0x36 && opcode <= 0x4e),
    BRANCH("Branch", opcode -> opcode >= 0x99 && opcode <= 0xab || opcode >= 0xc6 && opcode <= 0xc9),
    CONST("Const", opcode -> opcode >= 0x01 && opcode <= 0x14),
    ARITHMETIC("Arithmetic", opcode -> opcode >= 0x60 && opcode <= 0x98),
    ARRAY("Array", opcode -> opcode >= 0x2e && opcode <= 0x35 || opcode >= 0x4f && opcode <= 0x56 || opcode >= 0xbc && opcode <= 0xbe || opcode == 0xc5),
    FIELD("Field", opcode -> opcode >= 0xb2 && opcode <= 0xb5),
    STACK("Stack", opcode -> opcode == 0x00 || opcode >= 0x57 && opcode <= 0x5f),
    RETURN("Return", opcode -> opcode >= 0xac && opcode <= 0xb1 || opcode == 0xbf),
    OTHER("Other", opcode -> true);

    private final String displayName;
    private final IntPredicate opcodes;

    OpcodeCategory(String displayName, IntPredicate opcodes)
    {
        this.displayName = displayName;
        this.opcodes = opcodes;
    }

    static OpcodeCategory of(int opcode)
    {
        for (OpcodeCategory category : values())
        {
            if (category.opcodes.test(opcode))
            {
                return category;
            }
        }
        throw new IllegalStateException();
    }
}
