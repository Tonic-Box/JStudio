package com.tonic.service;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MemberLines;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.yabr.parser.attribute.Attribute;
import com.tonic.yabr.parser.attribute.CodeAttribute;
import com.tonic.yabr.parser.attribute.LocalVariableTableAttribute;
import com.tonic.yabr.parser.attribute.table.LocalVariableTableEntry;
import com.tonic.yabr.parser.attribute.table.LvtSupport;
import com.tonic.yabr.parser.constpool.Utf8Item;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;

/** Renames a local variable or parameter by editing its method's LocalVariableTable, adding one from the decompiler's recovered names when the method has none. */
public final class LocalVariableRenamer
{

    private LocalVariableRenamer()
    {
    }

    /** A located rename target: the class, method, local slot, current name and the exact LVT scope of the clicked occurrence, so only that entry is renamed. */
    public static final class Target
    {
        public final ClassEntryModel owner;
        public final String methodKey;
        public final int slot;
        public final String oldName;
        public final int startPc;
        public final int lengthPc;

        Target(ClassEntryModel owner, String methodKey, int slot, String oldName, int startPc, int lengthPc)
        {
            this.owner = owner;
            this.methodKey = methodKey;
            this.slot = slot;
            this.oldName = oldName;
            this.startPc = startPc;
            this.lengthPc = lengthPc;
        }
    }

    /**
     * Finds the local variable a word on a decompiled source line refers to, using a recovered table in memory for a method with no LVT.
     *
     * @param project the project the class is in
     * @param classEntry the class shown in the source view
     * @param lines where the source has what of the class
     * @param line the 1-based source line
     * @param word the clicked identifier
     * @return the target, preferring the entry in scope at the line, or null when the line maps to no method with code or no entry has that name
     */
    public static Target locate(ProjectModel project, ClassEntryModel classEntry, MemberLines lines, int line, String word)
    {
        for (Map.Entry<String, MemberLines> nested : lines.getNested().entrySet())
        {
            ClassEntryModel nestedClass = project == null ? null : project.getClass(nested.getKey());
            Target target = nestedClass == null ? null : locate(project, nestedClass, nested.getValue(), line, word);
            if (target != null)
            {
                return target;
            }
        }
        LineLoc loc = "this".equals(word) ? null : lineLoc(lines.getCode(), line);
        if (loc == null)
        {
            return null;
        }
        MethodEntry method = methodEntry(classEntry, loc.methodKey);
        CodeAttribute code = method != null ? method.getCodeAttribute() : null;
        if (code == null)
        {
            return null;
        }
        ClassFile cf = classEntry.getClassFile();
        LocalVariableTableAttribute lvt = localVariableTable(code);
        if (lvt == null)
        {
            lvt = Decompilers.of(cf).localVariableTableFor(method);
        }
        if (lvt == null)
        {
            return null;
        }
        LocalVariableTableEntry match = bestEntry(lvt, cf, word, loc.offset);
        if (match == null)
        {
            return null;
        }
        return new Target(classEntry, loc.methodKey, match.getIndex(), word, match.getStartPc(), match.getLengthPc());
    }

    /**
     * Checks whether a new name is already used by a local in another slot whose scope overlaps the target's.
     *
     * @param target the variable being renamed
     * @param newName the proposed name
     * @return true if the rename would collide; false when it would not, or the method or its table cannot be resolved
     */
    public static boolean wouldConflict(Target target, String newName)
    {
        MethodEntry method = methodEntry(target.owner, target.methodKey);
        CodeAttribute code = method != null ? method.getCodeAttribute() : null;
        if (code == null)
        {
            return false;
        }
        ClassFile cf = target.owner.getClassFile();
        LocalVariableTableAttribute lvt = localVariableTable(code);
        if (lvt == null)
        {
            lvt = Decompilers.of(cf).localVariableTableFor(method);
        }
        if (lvt == null)
        {
            return false;
        }
        int start = target.startPc;
        int end = target.startPc + target.lengthPc;
        for (LocalVariableTableEntry e : lvt.getLocalVariableTable())
        {
            if (e.getIndex() != target.slot && newName.equals(utf8(cf, e.getNameIndex()))
                    && e.getStartPc() < end && start < e.getStartPc() + e.getLengthPc())
            {
                return true;
            }
        }
        return false;
    }

    private static boolean isTargetEntry(LocalVariableTableEntry e, Target target, ClassFile cf)
    {
        return e.getIndex() == target.slot
                && e.getStartPc() == target.startPc
                && e.getLengthPc() == target.lengthPc
                && target.oldName.equals(utf8(cf, e.getNameIndex()));
    }

    /**
     * Renames a local variable by giving the class new bytecode, which gets a recovered variable table where it had none.
     *
     * @param classEntry the class
     * @param target the variable, from {@code locate}
     * @param newName the new name
     * @throws IOException if the class cannot be written and read back
     * @throws IllegalStateException if the method has no variable table and none can be recovered
     */
    public static void rename(ClassEntryModel classEntry, Target target, String newName) throws IOException
    {
        ClassFile cf = new ClassFile(new ByteArrayInputStream(classEntry.getClassFile().write()));
        MethodEntry method = methodEntry(cf, target.methodKey);
        LocalVariableTableAttribute lvt = tableToEdit(cf, method);

        ConstPool cp = cf.getConstPool();
        List<LocalVariableTableEntry> rebuilt = new ArrayList<>();
        for (LocalVariableTableEntry e : lvt.getLocalVariableTable())
        {
            rebuilt.add(isTargetEntry(e, target, cf) ? LvtSupport.entry(cp, e.getIndex(), newName, utf8(cf, e.getDescriptorIndex()), e.getStartPc(), e.getLengthPc()) : e);
        }
        lvt.setLocalVariableTable(rebuilt);
        classEntry.updateClassFile(cf);
    }

    private static LocalVariableTableAttribute tableToEdit(ClassFile cf, MethodEntry method)
    {
        CodeAttribute code = method != null ? method.getCodeAttribute() : null;
        if (code == null)
        {
            throw new IllegalStateException("The method has no code");
        }
        LocalVariableTableAttribute present = localVariableTable(code);
        if (present != null)
        {
            return present;
        }
        LocalVariableTableAttribute recovered = Decompilers.of(cf).localVariableTableFor(method);
        if (recovered == null)
        {
            throw new IllegalStateException("The method's local variables cannot be recovered");
        }
        code.getAttributes().add(recovered);
        return recovered;
    }

    private static LocalVariableTableEntry bestEntry(LocalVariableTableAttribute lvt, ClassFile cf, String word, int offset)
    {
        LocalVariableTableEntry any = null;
        for (LocalVariableTableEntry e : lvt.getLocalVariableTable())
        {
            if (!word.equals(utf8(cf, e.getNameIndex())))
            {
                continue;
            }
            any = e;
            if (offset >= 0 && offset >= e.getStartPc() && offset < e.getStartPc() + e.getLengthPc())
            {
                return e;
            }
        }
        return any;
    }

    private static LocalVariableTableAttribute localVariableTable(CodeAttribute code)
    {
        for (Attribute a : code.getAttributes())
        {
            if (a instanceof LocalVariableTableAttribute)
            {
                return (LocalVariableTableAttribute) a;
            }
        }
        return null;
    }

    private static MethodEntry methodEntry(ClassEntryModel classEntry, String methodKey)
    {
        int paren = methodKey.indexOf('(');
        if (paren <= 0)
        {
            return null;
        }
        MethodEntryModel me = classEntry.getMethod(methodKey.substring(0, paren), methodKey.substring(paren));
        return me != null ? me.getMethodEntry() : null;
    }

    private static MethodEntry methodEntry(ClassFile cf, String methodKey)
    {
        int paren = methodKey.indexOf('(');
        if (paren <= 0)
        {
            return null;
        }
        String name = methodKey.substring(0, paren);
        String desc = methodKey.substring(paren);
        for (MethodEntry m : cf.getMethods())
        {
            if (m.getName().equals(name) && m.getDesc().equals(desc))
            {
                return m;
            }
        }
        return null;
    }

    private static LineLoc lineLoc(Map<String, NavigableMap<Integer, Integer>> maps, int line)
    {
        String bestKey = null;
        int bestOffset = Integer.MAX_VALUE;
        for (Map.Entry<String, NavigableMap<Integer, Integer>> m : maps.entrySet())
        {
            for (Map.Entry<Integer, Integer> e : m.getValue().entrySet())
            {
                if (e.getValue() == line && e.getKey() < bestOffset)
                {
                    bestOffset = e.getKey();
                    bestKey = m.getKey();
                }
            }
        }
        return bestKey == null ? null : new LineLoc(bestKey, bestOffset);
    }

    private static String utf8(ClassFile cf, int index)
    {
        Object item = cf.getConstPool().getItem(index);
        return item instanceof Utf8Item ? ((Utf8Item) item).getValue() : null;
    }

    private static final class LineLoc
    {
        final String methodKey;
        final int offset;

        LineLoc(String methodKey, int offset)
        {
            this.methodKey = methodKey;
            this.offset = offset;
        }
    }
}
