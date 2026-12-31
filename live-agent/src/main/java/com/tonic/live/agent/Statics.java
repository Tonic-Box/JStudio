package com.tonic.live.agent;

import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.StaticField;
import com.tonic.live.protocol.StaticMethod;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import com.tonic.live.value.TypeNames;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Shows and changes the static fields of the target's classes and lists their static methods. */
final class Statics
{

    private final LoadedClasses classes;

    Statics(LoadedClasses classes)
    {
        this.classes = classes;
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_GET_STATICS, this::read);
        handlers.put(LiveProtocol.MSG_SET_STATIC, this::set);
        handlers.put(LiveProtocol.MSG_LIST_STATIC_METHODS, this::listMethods);
    }

    private void read(WireReader request, WireWriter reply) throws Exception
    {
        Class<?> type = classes.find(request.string());
        boolean initialized = Reflection.isInitialized(type);
        List<Field> fields = Reflection.staticFields(type);
        reply.i32(fields.size());
        for (Field field : fields)
        {
            Object value = initialized ? field.get(null) : null;
            String text = initialized ? Values.describe(value) : "(the class is not initialized yet)";
            new StaticField(field.getName(), TypeNames.descriptorOf(field.getType()), text, initialized ? kindOf(field, value) : LiveProtocol.STATIC_READONLY).write(reply);
        }
    }

    private static int kindOf(Field field, Object value)
    {
        if (Reflection.isFinal(field))
        {
            return LiveProtocol.STATIC_READONLY;
        }
        if (field.getType().isPrimitive())
        {
            return LiveProtocol.STATIC_PRIMITIVE;
        }
        return Values.canEdit(field.getType(), value) ? LiveProtocol.STATIC_STRING : LiveProtocol.STATIC_REFERENCE;
    }

    private void set(WireReader request, WireWriter reply) throws Exception
    {
        Class<?> type = classes.find(request.string());
        String name = request.string();
        String descriptor = request.string();
        String text = request.string();
        for (Field field : Reflection.staticFields(type))
        {
            if (field.getName().equals(name) && (descriptor.isEmpty() || TypeNames.descriptorOf(field.getType()).equals(descriptor)))
            {
                reply.string(LiveObjects.setField(null, field, text));
                return;
            }
        }
        throw new RequestException(type.getName() + " has no static field " + name);
    }

    private void listMethods(WireReader request, WireWriter reply) throws Exception
    {
        Class<?> type = classes.find(request.string());
        List<StaticMethod> methods = Arrays.stream(type.getDeclaredMethods()).filter(method -> Modifier.isStatic(method.getModifiers())).map(method -> new StaticMethod(method.getName(), TypeNames.descriptorOf(method))).collect(Collectors.toList());
        reply.list(methods, StaticMethod::write);
    }
}
