package com.tonic.ui.vm.debugger.inspector;

import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.ui.vm.model.ValueKind;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.ClassPool;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.service.ConsoleLogService;

import java.util.ArrayList;
import java.util.List;

/** Lists a heap object's fields through its class hierarchy, skipping synthetic and static fields. */
public class ObjectFieldEnumerator
{

    private static final int ACC_STATIC = 0x0008;
    private static final int ACC_FINAL = 0x0010;
    private static final int ACC_SYNTHETIC = 0x1000;

    private final ClassPool classPool;

    /**
     * Creates an enumerator that skips synthetic and static fields.
     *
     * @param classPool holds the object's classes
     */
    public ObjectFieldEnumerator(ClassPool classPool)
    {
        this.classPool = classPool;
    }

    /**
     * Lists the object's fields, its own class first and then each superclass up to but excluding Object; classes that fail to resolve are logged and cut the walk short.
     *
     * @param obj the object, or null
     * @return the fields, empty if the object is null
     */
    public List<FieldInfo> enumerate(ObjectInstance obj)
    {
        List<FieldInfo> fields = new ArrayList<>();

        if (obj == null)
        {
            return fields;
        }

        String className = obj.getClassName();
        enumerateHierarchy(obj, className, fields);

        return fields;
    }

    private void enumerateHierarchy(ObjectInstance obj, String className, List<FieldInfo> fields)
    {
        if (className == null || className.equals("java/lang/Object"))
        {
            return;
        }

        try
        {
            ClassFile classFile = classPool.get(className);
            if (classFile != null)
            {
                for (FieldEntry field : classFile.getFields())
                {
                    int access = field.getAccess();

                    if ((access & (ACC_STATIC | ACC_SYNTHETIC)) != 0 || isSyntheticName(field.getName()))
                    {
                        continue;
                    }

                    boolean isFinal = (access & ACC_FINAL) != 0;
                    String name = field.getName();
                    String descriptor = field.getDesc();

                    Object value = obj.getField(className, name, descriptor);
                    ValueKind kind = ValueKind.of(descriptor, value);

                    fields.add(new FieldInfo(name, descriptor, className, value, kind, isFinal));
                }

                String superClass = classFile.getSuperClassName();
                if (superClass != null && !superClass.equals("java/lang/Object"))
                {
                    enumerateHierarchy(obj, superClass, fields);
                }
            }
        }
        catch (Exception e)
        {
            ConsoleLogService.getInstance().error("[ObjectFieldEnumerator] Error enumerating " + className + ": " + e.getMessage());
        }
    }

    private boolean isSyntheticName(String name)
    {
        return name.startsWith("this$") ||
                name.startsWith("val$") ||
                name.startsWith("access$") ||
                name.contains("$assertionsDisabled");
    }
}
