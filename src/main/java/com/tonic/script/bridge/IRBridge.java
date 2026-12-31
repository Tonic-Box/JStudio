package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.cfg.IRMethod;
import com.tonic.yabr.analysis.ssa.ir.BinaryOpInstruction;
import com.tonic.yabr.analysis.ssa.ir.BranchInstruction;
import com.tonic.yabr.analysis.ssa.ir.ConstantInstruction;
import com.tonic.yabr.analysis.ssa.ir.FieldAccessInstruction;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.yabr.analysis.ssa.ir.InvokeInstruction;
import com.tonic.yabr.analysis.ssa.ir.ReturnInstruction;
import com.tonic.yabr.analysis.ssa.ir.UnaryOpInstruction;
import com.tonic.yabr.analysis.ssa.type.IRType;
import com.tonic.yabr.analysis.ssa.value.Constant;
import com.tonic.yabr.analysis.ssa.value.DoubleConstant;
import com.tonic.yabr.analysis.ssa.value.FloatConstant;
import com.tonic.yabr.analysis.ssa.value.IntConstant;
import com.tonic.yabr.analysis.ssa.value.LongConstant;
import com.tonic.yabr.analysis.ssa.value.NullConstant;
import com.tonic.yabr.analysis.ssa.value.StringConstant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Lets scripts change methods instruction by instruction, in the lifted form. */
public final class IRBridge extends AbstractHandlerBridge
{

    private static final Map<String, Predicate<IRInstruction>> EVENTS = new LinkedHashMap<>();

    static
    {
        EVENTS.put("forEachInstruction", instruction -> true);
        EVENTS.put("onBinaryOp", BinaryOpInstruction.class::isInstance);
        EVENTS.put("onUnaryOp", UnaryOpInstruction.class::isInstance);
        EVENTS.put("onInvoke", InvokeInstruction.class::isInstance);
        EVENTS.put("onGetField", instruction -> instruction instanceof FieldAccessInstruction && ((FieldAccessInstruction) instruction).isLoad());
        EVENTS.put("onPutField", instruction -> instruction instanceof FieldAccessInstruction && ((FieldAccessInstruction) instruction).isStore());
        EVENTS.put("onConstant", ConstantInstruction.class::isInstance);
        EVENTS.put("onBranch", BranchInstruction.class::isInstance);
        EVENTS.put("onReturn", ReturnInstruction.class::isInstance);
    }

    /**
     * Creates the bridge.
     *
     * @param target the class and method being worked on, handed to every handler
     */
    public IRBridge(ScriptValue target)
    {
        super("ir", target);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        addEvents(object, "forEachBlock");
        addEvents(object, EVENTS.keySet().toArray(new String[0]));
        object.function("constant", IRBridge::constant);
        object.function("intConstant", value -> IrNodes.wrap(new IntConstant(value.asInt())));
        object.function("longConstant", value -> IrNodes.wrap(new LongConstant(value.asLong())));
        object.function("stringConstant", value -> IrNodes.wrap(new StringConstant(value.asString())));
        object.function("nullConstant", () -> IrNodes.wrap(NullConstant.INSTANCE));
    }

    private static ScriptValue constant(ScriptValue value, ScriptValue type)
    {
        return IrNodes.wrap(value.isNull() ? NullConstant.INSTANCE : constant(value, type.isNull() ? "int" : type.asString()));
    }

    private static Constant constant(ScriptValue value, String type)
    {
        switch (type)
        {
            case "int":
                return new IntConstant(value.asInt());
            case "long":
                return new LongConstant(value.asLong());
            case "float":
                return new FloatConstant((float) value.asNumber());
            case "double":
                return new DoubleConstant(value.asNumber());
            case "string":
                return new StringConstant(value.asString());
            default:
                throw new ScriptException("There are no constants of type '" + type + "', only int, long, float, double and string");
        }
    }

    /**
     * Calls the handlers for what a method's code contains and changes the code as they ask.
     *
     * @param method the lifted method
     * @return how many changes were made
     */
    public int applyTo(IRMethod method)
    {
        handlersOf("forEachBlock").forEach(handler -> List.copyOf(method.getBlocks()).forEach(block -> call(handler, ScriptValue.of(IrNodes.wrap(block)))));
        return EVENTS.keySet().stream().mapToInt(event -> handlersOf(event).stream().mapToInt(handler -> apply(handler, EVENTS.get(event), method)).sum()).sum();
    }

    private int apply(ScriptFunction handler, Predicate<IRInstruction> wanted, IRMethod method)
    {
        int changes = 0;
        for (IRBlock block : method.getBlocks())
        {
            for (IRInstruction instruction : List.copyOf(block.getInstructions()))
            {
                if (wanted.test(instruction) && isChanged(instruction, block, call(handler, ScriptValue.of(IrNodes.wrap(instruction)))))
                {
                    changes++;
                }
            }
        }
        return changes;
    }

    private static boolean isChanged(IRInstruction instruction, IRBlock block, ScriptValue result)
    {
        if (isRemoval(result))
        {
            remove(instruction, block);
            return true;
        }

        Constant constant = result.asJava(Constant.class);
        if (constant != null)
        {
            replace(instruction, block, constant);
            return true;
        }
        return false;
    }

    private static void remove(IRInstruction instruction, IRBlock block)
    {
        if (instruction.isTerminator())
        {
            throw new ScriptException("'" + instruction + "' ends its block and cannot be removed");
        }
        if (instruction.getResult() != null && instruction.getResult().hasUses())
        {
            throw new ScriptException("'" + instruction + "' cannot be removed, because its result is used. A constant can take its place");
        }
        block.discardInstruction(instruction);
    }

    private static void replace(IRInstruction instruction, IRBlock block, Constant constant)
    {
        if (instruction.getResult() == null || !kindOf(constant.getType()).equals(kindOf(instruction.getResult().getType())))
        {
            throw new ScriptException("The constant " + constant + " cannot take the place of '" + instruction + "'");
        }

        int index = block.getInstructions().indexOf(instruction);
        ConstantInstruction replacement = new ConstantInstruction(instruction.getResult(), constant);
        block.discardInstruction(instruction);
        block.insertInstruction(index, replacement);
    }

    private static String kindOf(IRType type)
    {
        if (type.isReference())
        {
            return "reference";
        }
        String descriptor = type.getDescriptor();
        return "ZBSC".contains(descriptor) ? "I" : descriptor;
    }
}
