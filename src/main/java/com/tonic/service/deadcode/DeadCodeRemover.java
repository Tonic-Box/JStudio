package com.tonic.service.deadcode;

import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.instruction.InstructionFactory;
import com.tonic.yabr.analysis.instruction.PutFieldInstruction;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Removes selected dead classes, methods and fields from a project, first patching stores to write-only fields into same-size pops. */
public final class DeadCodeRemover
{

    private static final int OP_PUTSTATIC = 0xB3;
    private static final int OP_PUTFIELD = 0xB5;
    private static final byte POP = 0x57;
    private static final byte POP2 = 0x58;
    private static final byte NOP = 0x00;

    private DeadCodeRemover()
    {
    }

    /** How many classes, methods and fields were removed. */
    @Getter
    @RequiredArgsConstructor(access = AccessLevel.PACKAGE)
    public static final class Result
    {
        private final int classesRemoved;
        private final int methodsRemoved;
        private final int fieldsRemoved;
    }

    /**
     * Removes the given items: patches writers of write-only fields, drops methods and fields, then whole classes. To be run inside a project edit.
     *
     * @param project the project to modify
     * @param items the dead items to remove
     * @return the removal counts
     */
    public static Result apply(ProjectModel project, List<DeadItem> items)
    {
        Set<String> touched = new LinkedHashSet<>();

        for (DeadItem item : items)
        {
            if (item.getKind() == DeadItem.Kind.FIELD && item.isWriteOnly())
            {
                for (MethodReference writer : item.getWriters())
                {
                    ClassFile cf = classFile(project, writer.getOwner());
                    if (cf != null && patchWriter(project.getClassPool(), cf, writer, item))
                    {
                        touched.add(writer.getOwner());
                    }
                }
            }
        }

        int methods = 0;
        int fields = 0;
        for (DeadItem item : items)
        {
            ClassFile cf = classFile(project, item.getOwner());
            if (cf == null)
            {
                continue;
            }
            if (item.getKind() == DeadItem.Kind.METHOD && cf.removeMethod(item.getName(), item.getDesc()))
            {
                methods++;
                touched.add(item.getOwner());
            }
            else if (item.getKind() == DeadItem.Kind.FIELD && cf.removeField(item.getName(), item.getDesc()))
            {
                fields++;
                touched.add(item.getOwner());
            }
        }

        List<String> gone = items.stream().filter(item -> item.getKind() == DeadItem.Kind.CLASS).map(DeadItem::getOwner).collect(Collectors.toList());
        Set<String> removed = project.removeClasses(gone);
        touched.removeAll(removed);
        touched.forEach(owner -> project.getClass(owner).bytecodeChanged());
        return new Result(removed.size(), methods, fields);
    }

    private static boolean patchWriter(ClassPool pool, ClassFile cf, MethodReference writer, DeadItem field)
    {
        MethodEntry method = findMethod(cf, writer.getName(), writer.getDescriptor());
        if (method == null || method.getCodeAttribute() == null)
        {
            return false;
        }
        CodeAttribute code = method.getCodeAttribute();
        byte[] bytes = code.getCode();
        List<Instruction> instructions = InstructionFactory.parse(bytes, cf.getConstPool());
        boolean cat2 = field.getDesc().equals("J") || field.getDesc().equals("D");
        boolean changed = false;
        for (Instruction ins : instructions)
        {
            if (!(ins instanceof PutFieldInstruction))
            {
                continue;
            }
            PutFieldInstruction put = (PutFieldInstruction) ins;
            FieldEntry stored = field.getName().equals(put.getFieldName()) ? pool.findField(put.getOwnerClass(), put.getFieldName(), put.getFieldDescriptor()) : null;
            if (stored == null || !stored.getOwnerName().equals(field.getOwner()) || !stored.getDesc().equals(field.getDesc()))
            {
                continue;
            }
            int off = ins.getOffset();
            if (put.getOpcode() == OP_PUTSTATIC)
            {
                bytes[off] = cat2 ? POP2 : POP;
                bytes[off + 1] = NOP;
                bytes[off + 2] = NOP;
            }
            else if (put.getOpcode() == OP_PUTFIELD)
            {
                bytes[off] = cat2 ? POP2 : POP;
                bytes[off + 1] = POP;
                bytes[off + 2] = NOP;
            }
            else
            {
                continue;
            }
            changed = true;
        }
        if (changed)
        {
            code.setCode(bytes);
        }
        return changed;
    }

    private static MethodEntry findMethod(ClassFile cf, String name, String desc)
    {
        for (MethodEntry m : cf.getMethods())
        {
            if (m.getName().equals(name) && m.getDesc().equals(desc))
            {
                return m;
            }
        }
        return null;
    }

    private static ClassFile classFile(ProjectModel project, String internalName)
    {
        ClassEntryModel entry = project.getClass(internalName);
        return entry != null ? entry.getClassFile() : null;
    }
}
