package com.tonic.service.debug;

import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.frame.Frame;
import com.tonic.yabr.analysis.frame.FrameException;
import com.tonic.yabr.analysis.frame.FrameGenerator;
import com.tonic.yabr.analysis.frame.VerificationType;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.source.decompile.ClassDecompiler;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.LocalVariableTableAttribute;
import com.tonic.yabr.parser.attribute.table.LocalVariableTableEntry;
import com.tonic.yabr.type.TypeDescriptor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;

/** The local variables of a method at each instruction, under the names the decompiled source shows. Their types follow from the code, so it does not matter whether the class records its variables. */
final class LocalSlots
{
    private static final int ACC_STATIC = 0x0008;
    private static final int FIRST_STORE = 0x36;
    private static final int FIRST_SHORT_STORE = 0x3B;
    private static final int LAST_SHORT_STORE = 0x4E;
    private static final int WIDE = 0xC4;

    private final boolean ofStaticMethod;
    private final int parameterSlots;
    private final List<Variable> recorded = new ArrayList<>();
    private final boolean exactRanges;
    private final Map<Integer, Integer> indexOfOffset = new HashMap<>();
    private final Map<Integer, TreeSet<Integer>> stores = new HashMap<>();
    private final List<Frame> frames;

    /** A variable the class records or the decompiler names. */
    private static final class Variable
    {
        private final int slot;
        private final String name;
        private final String descriptor;
        private final int start;
        private final int end;

        private Variable(LocalVariableTableEntry entry, ConstPool pool)
        {
            this.slot = entry.getIndex();
            this.name = pool.getUtf8(entry.getNameIndex());
            this.descriptor = pool.getUtf8(entry.getDescriptorIndex());
            this.start = entry.getStartPc();
            this.end = start + entry.getLengthPc();
        }

        private boolean covers(int offset)
        {
            return offset >= start && offset < end;
        }

        private int distanceTo(int offset)
        {
            return covers(offset) ? 0 : Math.min(Math.abs(offset - start), Math.abs(offset - end));
        }
    }

    /**
     * Looks at the variables of a method. This can take as long as decompiling the method.
     *
     * @param copy a copy of its class, which may get further names in its constant pool
     * @param method the method, which is left as it is
     */
    LocalSlots(ClassFile copy, MethodEntry method)
    {
        MethodEntry own = copy.getMethods().stream().filter(candidate -> candidate.getName().equals(method.getName()) && candidate.getDesc().equals(method.getDesc())).findFirst().orElseThrow();

        this.ofStaticMethod = (own.getAccess() & ACC_STATIC) != 0;
        this.parameterSlots = TypeDescriptor.argumentsSize(own.getDesc()) + (ofStaticMethod ? 0 : 1);

        LocalVariableTableAttribute table = tableOf(own);
        this.exactRanges = table != null;
        LocalVariableTableAttribute names = table != null ? table : new ClassDecompiler(copy).localVariableTableFor(own);
        if (names != null)
        {
            names.getLocalVariableTable().forEach(entry -> recorded.add(new Variable(entry, copy.getConstPool())));
        }

        CodeWriter code = new CodeWriter(own);
        List<Instruction> instructions = List.copyOf(code.getInstructionList());
        byte[] bytes = own.getCodeAttribute().getCode();
        for (int i = 0; i < instructions.size(); i++)
        {
            int offset = instructions.get(i).getOffset();
            indexOfOffset.put(offset, i);
            int slot = storedSlot(bytes, offset);
            if (slot >= 0)
            {
                stores.computeIfAbsent(slot, key -> new TreeSet<>()).add(offset);
            }
        }
        this.frames = framesOf(own, instructions, code);
    }

    private static LocalVariableTableAttribute tableOf(MethodEntry method)
    {
        for (Attribute attribute : method.getCodeAttribute().getAttributes())
        {
            if (attribute instanceof LocalVariableTableAttribute)
            {
                return (LocalVariableTableAttribute) attribute;
            }
        }
        return null;
    }

    private static List<Frame> framesOf(MethodEntry method, List<Instruction> instructions, CodeWriter code)
    {
        try
        {
            return FrameGenerator.framesBefore(method, instructions, code.getExceptionTable());
        }
        catch (FrameException e)
        {
            return List.of();
        }
    }

    private static int storedSlot(byte[] code, int offset)
    {
        int opcode = code[offset] & 0xFF;
        if (opcode >= FIRST_SHORT_STORE && opcode <= LAST_SHORT_STORE)
        {
            return (opcode - FIRST_SHORT_STORE) % 4;
        }
        if (opcode >= FIRST_STORE && opcode < FIRST_SHORT_STORE)
        {
            return code[offset + 1] & 0xFF;
        }
        boolean wideStore = opcode == WIDE && (code[offset + 1] & 0xFF) >= FIRST_STORE && (code[offset + 1] & 0xFF) < FIRST_SHORT_STORE;
        return wideStore ? (code[offset + 2] & 0xFF) << 8 | code[offset + 3] & 0xFF : -1;
    }

    /**
     * Lists the variables that hold a value before an instruction runs.
     *
     * @param offset the bytecode offset of the instruction
     * @return the variables in slot order, without the object the method was called on
     */
    List<LocalSlot> at(int offset)
    {
        Integer index = indexOfOffset.get(offset);
        Frame frame = index == null || index >= frames.size() ? null : frames.get(index);
        if (frame == null)
        {
            return recordedAt(offset);
        }
        List<LocalSlot> slots = new ArrayList<>();
        for (int slot = ofStaticMethod ? 0 : 1; slot < frame.getLocalCount(); slot++)
        {
            VerificationType type = frame.getLocal(slot);
            if (type.getKind() == VerificationType.Kind.TOP || type.getKind() == VerificationType.Kind.RETURN_ADDRESS)
            {
                continue;
            }
            describe(slot, type, offset).ifPresent(slots::add);
        }
        return slots;
    }

    private List<LocalSlot> recordedAt(int offset)
    {
        List<LocalSlot> slots = new ArrayList<>();
        recorded.stream().filter(variable -> variable.covers(offset) && (ofStaticMethod || variable.slot != 0)).sorted(Comparator.comparingInt(variable -> variable.slot)).forEach(variable -> slots.add(slotOf(variable)));
        return slots;
    }

    private Optional<LocalSlot> describe(int slot, VerificationType type, int offset)
    {
        String descriptor = descriptorOf(type);
        List<Variable> candidates = new ArrayList<>();
        boolean known = false;
        for (Variable variable : recorded)
        {
            known |= variable.slot == slot;
            if (variable.slot == slot && kindOf(variable.descriptor) == kindOf(descriptor) && (!exactRanges || variable.covers(offset)))
            {
                candidates.add(variable);
            }
        }
        Optional<LocalSlot> named = candidates.stream().min(Comparator.comparingInt(variable -> variable.distanceTo(offset))).map(this::slotOf);
        return named.isPresent() || exactRanges && known ? named : Optional.of(new LocalSlot(slot, "slot " + slot, descriptor, assignedAt(slot, 0)));
    }

    private LocalSlot slotOf(Variable variable)
    {
        return new LocalSlot(variable.slot, variable.name, variable.descriptor, assignedAt(variable.slot, variable.start));
    }

    private int assignedAt(int slot, int start)
    {
        TreeSet<Integer> offsets = stores.getOrDefault(slot, new TreeSet<>());
        if (offsets.isEmpty() || slot < parameterSlots && start == 0)
        {
            return -1;
        }
        Integer before = offsets.lower(start);
        return before != null ? before : offsets.first();
    }

    private static char kindOf(String descriptor)
    {
        switch (descriptor.charAt(0))
        {
            case 'Z':
            case 'B':
            case 'C':
            case 'S':
                return 'I';
            case '[':
                return 'L';
            default:
                return descriptor.charAt(0);
        }
    }

    private static String descriptorOf(VerificationType type)
    {
        switch (type.getKind())
        {
            case INTEGER:
                return "I";
            case FLOAT:
                return "F";
            case LONG:
                return "J";
            case DOUBLE:
                return "D";
            case OBJECT:
                return type.getClassName().startsWith("[") ? type.getClassName() : "L" + type.getClassName() + ";";
            default:
                return "Ljava/lang/Object;";
        }
    }
}
