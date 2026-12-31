package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.ir.BinaryOpInstruction;
import com.tonic.yabr.analysis.ssa.ir.BranchInstruction;
import com.tonic.yabr.analysis.ssa.ir.ConstantInstruction;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewArrayInstruction;
import com.tonic.yabr.analysis.ssa.ir.NewInstruction;
import com.tonic.yabr.analysis.ssa.ir.ReturnInstruction;
import com.tonic.yabr.analysis.ssa.ir.TypeCheckInstruction;
import com.tonic.yabr.analysis.ssa.ir.UnaryOpInstruction;
import com.tonic.yabr.analysis.ssa.type.IRType;
import com.tonic.yabr.analysis.ssa.value.Constant;
import com.tonic.yabr.analysis.ssa.value.SSAValue;
import com.tonic.yabr.analysis.ssa.value.Value;
import java.util.List;
import java.util.stream.Collectors;

/** Shows the blocks, instructions and values of lifted code to scripts. */
final class IrNodes
{

    private IrNodes()
    {
    }

    /**
     * Shows a block.
     *
     * @param block the block
     * @return what scripts see
     */
    static ScriptObject wrap(IRBlock block)
    {
        return new ScriptObject(block).value("type", "IRBlock").value("id", block.getId()).value("instructionCount", block.getInstructions().size()).lazy("instructions", () -> wrapInstructions(block.getInstructions()));
    }

    private static List<ScriptObject> wrapInstructions(List<IRInstruction> instructions)
    {
        return instructions.stream().map(IrNodes::wrap).collect(Collectors.toList());
    }

    /**
     * Shows an instruction.
     *
     * @param instruction the instruction
     * @return what scripts see
     */
    static ScriptObject wrap(IRInstruction instruction)
    {
        ScriptObject object = new ScriptObject(instruction).value("type", instruction.getClass().getSimpleName()).value("blockId", instruction.getBlock() == null ? null : instruction.getBlock().getId());
        object.lazy("result", () -> wrap(instruction.getResult()));
        if (instruction instanceof BinaryOpInstruction)
        {
            BinaryOpInstruction operation = (BinaryOpInstruction) instruction;
            object.value("op", operation.getOp().name()).lazy("left", () -> wrap(operation.getLeft())).lazy("right", () -> wrap(operation.getRight()));
        }
        else if (instruction instanceof UnaryOpInstruction)
        {
            UnaryOpInstruction operation = (UnaryOpInstruction) instruction;
            object.value("op", operation.getOp().name()).lazy("operand", () -> wrap(operation.getOperand()));
        }
        else if (instruction instanceof InvokeInstruction)
        {
            InvokeInstruction invoke = (InvokeInstruction) instruction;
            object.value("name", invoke.getName()).value("methodName", invoke.getName()).value("owner", invoke.getOwner()).value("descriptor", invoke.getDescriptor()).value("invokeType", invoke.getInvokeType().name());
            object.lazy("args", () -> invoke.getArguments().stream().map(IrNodes::wrap).collect(Collectors.toList()));
        }
        else if (instruction instanceof FieldAccessInstruction)
        {
            FieldAccessInstruction access = (FieldAccessInstruction) instruction;
            object.value("name", access.getName()).value("fieldName", access.getName()).value("owner", access.getOwner()).value("descriptor", access.getDescriptor());
            object.value("isStatic", access.isStatic()).value("isLoad", access.isLoad()).value("isStore", access.isStore()).lazy("objectRef", () -> wrap(access.getObjectRef()));
            if (access.isStore())
            {
                object.lazy("value", () -> wrap(access.getValue()));
            }
        }
        else if (instruction instanceof ConstantInstruction)
        {
            object.value("value", wrap(((ConstantInstruction) instruction).getConstant()));
        }
        else if (instruction instanceof BranchInstruction)
        {
            BranchInstruction branch = (BranchInstruction) instruction;
            object.value("condition", branch.getCondition() == null ? "" : branch.getCondition().name()).lazy("left", () -> wrap(branch.getLeft())).lazy("right", () -> wrap(branch.getRight()));
            object.value("trueTarget", labelOf(branch.getTrueTarget())).value("falseTarget", labelOf(branch.getFalseTarget()));
        }
        else if (instruction instanceof ReturnInstruction)
        {
            object.value("isVoidReturn", ((ReturnInstruction) instruction).isVoidReturn()).lazy("value", () -> wrap(((ReturnInstruction) instruction).getReturnValue()));
        }
        else if (instruction instanceof NewInstruction)
        {
            object.value("className", ((NewInstruction) instruction).getClassName());
        }
        else if (instruction instanceof NewArrayInstruction)
        {
            object.value("elementType", nameOf(((NewArrayInstruction) instruction).getElementType()));
        }
        else if (instruction instanceof TypeCheckInstruction)
        {
            TypeCheckInstruction check = (TypeCheckInstruction) instruction;
            object.value("targetType", nameOf(check.getTargetType())).value("isCast", check.isCast()).value("isInstanceOf", check.isInstanceOf()).lazy("operand", () -> wrap(check.getOperand()));
        }
        return object;
    }

    private static String labelOf(IRBlock block)
    {
        return block == null ? null : "block_" + block.getId();
    }

    /**
     * Names a type.
     *
     * @param type the type, or null
     * @return its name, or null
     */
    static String nameOf(IRType type)
    {
        return type == null ? null : type.toString();
    }

    /**
     * Shows a value.
     *
     * @param value the value, or null
     * @return what scripts see
     */
    static ScriptValue wrap(Value value)
    {
        if (value == null)
        {
            return ScriptValue.NULL;
        }

        ScriptObject object = new ScriptObject(value).value("type", value.getClass().getSimpleName()).value("isConstant", value instanceof Constant).value("irType", nameOf(value.getType()));
        if (value instanceof SSAValue)
        {
            object.value("id", ((SSAValue) value).getId()).value("name", ((SSAValue) value).getName());
        }
        else if (value instanceof Constant)
        {
            Object held = ((Constant) value).getValue();
            object.value("value", held instanceof String || held instanceof Number ? held : held == null ? null : held.toString());
            object.value("constantType", value.getClass().getSimpleName().replace("Constant", "").toLowerCase());
        }
        return ScriptValue.of(object);
    }
}
