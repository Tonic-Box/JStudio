package com.tonic.plugin.context;

import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.plugin.api.VmDebugApi.ArgSpec;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.VmRun;
import com.tonic.service.vm.VmValueConverter;
import com.tonic.util.DescriptorParser;

import java.util.Collections;
import java.util.List;
import java.util.Map;

final class VmValueBuilder
{

    private VmValueBuilder()
    {
    }

    static Object[] build(VmInstance vm, List<ArgSpec> specs)
    {
        if (specs == null)
        {
            return new Object[0];
        }
        Object[] out = new Object[specs.size()];
        for (int i = 0; i < specs.size(); i++)
        {
            out[i] = build(vm, specs.get(i));
        }
        return out;
    }

    static Object build(VmInstance vm, ArgSpec spec)
    {
        if (spec == null)
        {
            return null;
        }
        switch (spec.getKind())
        {
            case NULL:
                return null;
            case INT:
                return ((Number) spec.getValue()).intValue();
            case LONG:
                return ((Number) spec.getValue()).longValue();
            case FLOAT:
                return ((Number) spec.getValue()).floatValue();
            case DOUBLE:
                return ((Number) spec.getValue()).doubleValue();
            case BYTE:
                return ((Number) spec.getValue()).byteValue();
            case SHORT:
                return ((Number) spec.getValue()).shortValue();
            case BOOLEAN:
                return asBoolean(spec.getValue());
            case CHAR:
                return asChar(spec.getValue());
            case STRING:
                return spec.getValue() == null ? null : vm.getVm().newString((String) spec.getValue());
            case ARRAY:
                return buildArray(vm, spec);
            case OBJECT:
                return buildObject(vm, spec);
            default:
                return null;
        }
    }

    private static ArrayInstance buildArray(VmInstance vm, ArgSpec spec)
    {
        String component = spec.getComponentType();
        List<ArgSpec> elements = spec.getElements() != null ? spec.getElements() : Collections.emptyList();
        ArrayInstance array = vm.getVm().newArray(component, elements.size());
        for (int i = 0; i < elements.size(); i++)
        {
            array.set(i, vm.getConverter().toVm(build(vm, elements.get(i)), component));
        }
        return array;
    }

    private static ObjectInstance buildObject(VmInstance vm, ArgSpec spec)
    {
        ObjectInstance object = vm.getVm().newObject(spec.getClassName());
        if (spec.getFields() != null)
        {
            for (Map.Entry<String, ArgSpec> entry : spec.getFields().entrySet())
            {
                FieldEntryModel field = resolveField(spec.getClassName(), entry.getKey());
                object.setField(field.getOwner().getClassName(), field.getName(), field.getDescriptor(), vm.getConverter().toVm(build(vm, entry.getValue()), field.getDescriptor()));
            }
        }
        else if (spec.getConstructorDescriptor() != null)
        {
            String descriptor = spec.getConstructorDescriptor();
            Object[] ctorArgs = vm.getConverter().toVmAll(build(vm, spec.getConstructorArgs()), DescriptorParser.parameterDescriptors(descriptor));
            VmRun run = vm.execute(vm.requireMethod(spec.getClassName(), "<init>", descriptor), null, VmValueConverter.withReceiver(object, ctorArgs));
            if (!run.isSuccess())
            {
                throw new IllegalArgumentException("Constructor " + spec.getClassName() + descriptor + " failed: " + run.getFailure());
            }
        }
        return object;
    }

    private static FieldEntryModel resolveField(String className, String fieldName)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        ClassEntryModel entry = project != null ? project.findClassByName(className) : null;
        while (entry != null)
        {
            for (FieldEntryModel field : entry.getFields())
            {
                if (field.getName().equals(fieldName) && !field.isStatic())
                {
                    return field;
                }
            }
            String superName = entry.getSuperClassName();
            entry = superName != null ? project.findClassByName(superName) : null;
        }
        throw new IllegalArgumentException("Instance field not found: " + className + "." + fieldName);
    }

    private static boolean asBoolean(Object value)
    {
        if (value instanceof Boolean)
        {
            return (Boolean) value;
        }
        if (value instanceof Number)
        {
            return ((Number) value).intValue() != 0;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private static char asChar(Object value)
    {
        if (value instanceof Character)
        {
            return (Character) value;
        }
        if (value instanceof Number)
        {
            return (char) ((Number) value).intValue();
        }
        String s = String.valueOf(value);
        return s.isEmpty() ? '\0' : s.charAt(0);
    }
}
