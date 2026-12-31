package com.tonic.ui.editor.constpool;

import com.tonic.yabr.parser.ConstPool;
import com.tonic.yabr.parser.constpool.*;
import com.tonic.yabr.parser.constpool.structure.*;

import java.util.ArrayList;
import java.util.List;

/** Describes the constants of a class. A constant that refers to one that is not there shows its number instead. */
final class ConstPoolReader
{

    private static final String[] HANDLE_KINDS = {"kind0", "getField", "getStatic", "putField", "putStatic", "invokeVirtual", "invokeStatic", "invokeSpecial", "newInvokeSpecial", "invokeInterface"};

    private final ConstPool constants;

    private ConstPoolReader(ConstPool constants)
    {
        this.constants = constants;
    }

    static List<ConstPoolEntry> read(ConstPool constants)
    {
        ConstPoolReader reader = new ConstPoolReader(constants);
        List<ConstPoolEntry> entries = new ArrayList<>();
        for (int i = 1; i < constants.getCount(); i++)
        {
            Item<?> item = constants.getItem(i);
            if (item != null)
            {
                entries.add(reader.describe(i, item));
            }
        }
        return entries;
    }

    private ConstPoolEntry describe(int index, Item<?> item)
    {
        if (item instanceof Utf8Item)
        {
            return new ConstPoolEntry(index, "Utf8", '"' + ((Utf8Item) item).getValue() + '"');
        }
        if (item instanceof IntegerItem)
        {
            return new ConstPoolEntry(index, "Integer", String.valueOf(item.getValue()));
        }
        if (item instanceof FloatItem)
        {
            return new ConstPoolEntry(index, "Float", item.getValue() + "f");
        }
        if (item instanceof LongItem)
        {
            return new ConstPoolEntry(index, "Long", item.getValue() + "L");
        }
        if (item instanceof DoubleItem)
        {
            return new ConstPoolEntry(index, "Double", item.getValue() + "d");
        }
        if (item instanceof ClassRefItem)
        {
            String name = text(((ClassRefItem) item).getNameIndex());
            return new ConstPoolEntry(index, "Class", name.replace('/', '.'), name);
        }
        if (item instanceof StringRefItem)
        {
            return new ConstPoolEntry(index, "String", '"' + text(((StringRefItem) item).getValue()) + '"');
        }
        if (item instanceof FieldRefItem)
        {
            FieldRef field = ((FieldRefItem) item).getValue();
            return new ConstPoolEntry(index, "FieldRef", member(field.getClassIndex(), field.getNameAndTypeIndex(), " : "));
        }
        if (item instanceof MethodRefItem)
        {
            MethodRef method = ((MethodRefItem) item).getValue();
            return new ConstPoolEntry(index, "MethodRef", member(method.getClassIndex(), method.getNameAndTypeIndex(), ""));
        }
        if (item instanceof InterfaceRefItem)
        {
            InterfaceRef method = ((InterfaceRefItem) item).getValue();
            return new ConstPoolEntry(index, "InterfaceRef", member(method.getClassIndex(), method.getNameAndTypeIndex(), ""));
        }
        return describeRare(index, item);
    }

    private ConstPoolEntry describeRare(int index, Item<?> item)
    {
        if (item instanceof NameAndTypeRefItem)
        {
            NameAndType pair = ((NameAndTypeRefItem) item).getValue();
            return new ConstPoolEntry(index, "NameAndType", text(pair.getNameIndex()) + " : " + text(pair.getDescriptorIndex()));
        }
        if (item instanceof MethodHandleItem)
        {
            MethodHandleItem handle = (MethodHandleItem) item;
            int kind = handle.getReferenceKind();
            return new ConstPoolEntry(index, "MethodHandle", (kind < HANDLE_KINDS.length ? HANDLE_KINDS[kind] : "kind" + kind) + " #" + handle.getReferenceIndex());
        }
        if (item instanceof MethodTypeItem)
        {
            return new ConstPoolEntry(index, "MethodType", text(((MethodTypeItem) item).getValue()));
        }
        if (item instanceof InvokeDynamicItem)
        {
            InvokeDynamic call = ((InvokeDynamicItem) item).getValue();
            return new ConstPoolEntry(index, "InvokeDynamic", bootstrapped(call.getBootstrapMethodAttrIndex(), call.getNameAndTypeIndex()));
        }
        if (item instanceof ConstantDynamicItem)
        {
            ConstantDynamic constant = ((ConstantDynamicItem) item).getValue();
            return new ConstPoolEntry(index, "Dynamic", bootstrapped(constant.getBootstrapMethodAttrIndex(), constant.getNameAndTypeIndex()));
        }
        if (item instanceof PackageItem)
        {
            return new ConstPoolEntry(index, "Package", text(((PackageItem) item).getValue()).replace('/', '.'));
        }
        if (item instanceof ModuleItem)
        {
            return new ConstPoolEntry(index, "Module", text(((ModuleItem) item).getValue()));
        }
        return new ConstPoolEntry(index, "Unknown", "");
    }

    private String member(int classIndex, int nameAndTypeIndex, String separator)
    {
        ClassRefItem owner = at(classIndex, ClassRefItem.class);
        NameAndTypeRefItem pair = at(nameAndTypeIndex, NameAndTypeRefItem.class);
        String ownerName = owner == null ? "#" + classIndex : text(owner.getNameIndex()).replace('/', '.');
        return ownerName + "." + (pair == null ? "#" + nameAndTypeIndex : text(pair.getValue().getNameIndex()) + separator + text(pair.getValue().getDescriptorIndex()));
    }

    private String bootstrapped(int bootstrapMethod, int nameAndTypeIndex)
    {
        NameAndTypeRefItem pair = at(nameAndTypeIndex, NameAndTypeRefItem.class);
        return "bootstrap#" + bootstrapMethod + " " + (pair == null ? "#" + nameAndTypeIndex : text(pair.getValue().getNameIndex()));
    }

    private String text(int index)
    {
        Utf8Item text = at(index, Utf8Item.class);
        return text == null ? "#" + index : text.getValue();
    }

    private <I> I at(int index, Class<I> type)
    {
        Item<?> item = index > 0 && index < constants.getCount() ? constants.getItem(index) : null;
        return type.isInstance(item) ? type.cast(item) : null;
    }
}
