package com.tonic.live.agent;

import com.tonic.live.protocol.FieldPage;
import com.tonic.live.protocol.InstancePage;
import com.tonic.live.protocol.LiveField;
import com.tonic.live.protocol.LiveInstance;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.WalkEnd;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import com.tonic.live.value.TypeNames;
import com.tonic.live.value.ValueParseException;
import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Finds the target's objects, shows what they hold and changes it. JStudio knows an object by a number, which does not keep it from being collected. */
final class LiveObjects
{

    private final LoadedClasses classes;
    private final Map<Handle, Handle> handles = new HashMap<>();
    private final Map<Long, Handle> byId = new HashMap<>();
    private final ReferenceQueue<Object> collected = new ReferenceQueue<>();
    private long lastId;

    LiveObjects(LoadedClasses classes)
    {
        this.classes = classes;
    }

    /** The number of one object, equal to another number of the same object. */
    private static final class Handle extends WeakReference<Object>
    {
        private final int hash;
        private long id;

        private Handle(Object object, ReferenceQueue<Object> collected)
        {
            super(object, collected);
            this.hash = System.identityHashCode(object);
        }

        @Override
        public int hashCode()
        {
            return hash;
        }

        @Override
        public boolean equals(Object other)
        {
            return this == other || other instanceof Handle && get() != null && get() == ((Handle) other).get();
        }
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_LIST_INSTANCES, this::list);
        handlers.put(LiveProtocol.MSG_INSTANCE_FIELDS, this::readFields);
        handlers.put(LiveProtocol.MSG_SET_INSTANCE_FIELD, this::set);
    }

    private long idOf(Object object)
    {
        for (Reference<?> gone = collected.poll(); gone != null; gone = collected.poll())
        {
            handles.remove(gone);
            byId.remove(((Handle) gone).id);
        }
        Handle handle = new Handle(object, collected);
        Handle known = handles.putIfAbsent(handle, handle);
        if (known != null)
        {
            return known.id;
        }
        handle.id = ++lastId;
        byId.put(handle.id, handle);
        return handle.id;
    }

    private Object find(long id) throws RequestException
    {
        Handle handle = byId.get(id);
        Object object = handle == null ? null : handle.get();
        if (object == null)
        {
            throw new RequestException("The program no longer uses this object");
        }
        return object;
    }

    private void list(WireReader request, WireWriter reply) throws Exception
    {
        String name = request.string();
        boolean withSubclasses = request.bool();
        int maxInstances = request.i32();
        int maxVisited = request.i32();
        Class<?> type = classes.find(name);
        Map<Long, LiveInstance> found = new LinkedHashMap<>();
        if (request.bool())
        {
            Object[] parked = DropBox.take();
            Arrays.stream(parked).filter(object -> withSubclasses || object.getClass().getName().equals(type.getName())).forEach(object -> addTo(found, object));
            new InstancePage(new ArrayList<>(found.values()), parked.length >= maxInstances ? WalkEnd.RESULT_LIMIT : WalkEnd.COMPLETE).write(reply);
            return;
        }
        HeapWalk walk = new HeapWalk(new InstanceFinder(withSubclasses ? type::isInstance : object -> object.getClass() == type, maxInstances, found), maxVisited);
        walk.addRoots(classes.all());
        WalkEnd end = walk.run();
        new InstancePage(new ArrayList<>(found.values()), end).write(reply);
    }

    private void addTo(Map<Long, LiveInstance> found, Object object)
    {
        found.computeIfAbsent(idOf(object), id -> new LiveInstance(id, Values.label(object)));
    }

    private final class InstanceFinder implements HeapWalk.Visitor
    {
        private final Predicate<Object> wanted;
        private final int most;
        private final Map<Long, LiveInstance> found;

        private InstanceFinder(Predicate<Object> wanted, int most, Map<Long, LiveInstance> found)
        {
            this.wanted = wanted;
            this.most = most;
            this.found = found;
        }

        @Override
        public void object(Object object)
        {
            if (wanted.test(object))
            {
                addTo(found, object);
            }
        }

        @Override
        public boolean wants(Class<?> primitive)
        {
            return false;
        }

        @Override
        public void value(Object owner, Field field, int index, Object value)
        {
            if (wanted.test(value) && !isFull())
            {
                addTo(found, value);
            }
        }

        @Override
        public boolean isFull()
        {
            return found.size() >= most;
        }
    }

    private void readFields(WireReader request, WireWriter reply) throws Exception
    {
        Object object = find(request.i64());
        int first = Math.max(0, request.i32());
        int most = request.i32();
        List<LiveField> fields = new ArrayList<>();
        if (object.getClass().isArray())
        {
            int length = Array.getLength(object);
            Class<?> type = object.getClass().getComponentType();
            for (int i = first; i < length && i - first < most; i++)
            {
                fields.add(describe("", "[" + i + "]", type, Array.get(object, i), false));
            }
            new FieldPage(TypeNames.descriptorOf(object.getClass()), fields, length).write(reply);
            return;
        }
        for (Field field : Reflection.instanceFields(object.getClass()))
        {
            fields.add(describe(field.getDeclaringClass().getName(), field.getName(), field.getType(), field.get(object), Reflection.isFinal(field)));
        }
        new FieldPage(TypeNames.descriptorOf(object.getClass()), fields, fields.size()).write(reply);
    }

    private LiveField describe(String declaringClass, String name, Class<?> type, Object value, boolean fixed)
    {
        boolean reference = value != null && !Values.isValue(value);
        return new LiveField(declaringClass, name, TypeNames.descriptorOf(type), Values.describe(value), reference ? idOf(value) : 0, !fixed && Values.canEdit(type, value));
    }

    private void set(WireReader request, WireWriter reply) throws Exception
    {
        Object object = find(request.i64());
        String declaringClass = request.string();
        String name = request.string();
        String type = request.string();
        String text = request.string();
        if (object.getClass().isArray())
        {
            reply.string(setElement(object, Integer.parseInt(name.substring(1, name.length() - 1)), text));
            return;
        }
        for (Field field : Reflection.instanceFields(object.getClass()))
        {
            if (field.getName().equals(name) && field.getDeclaringClass().getName().equals(declaringClass) && TypeNames.descriptorOf(field.getType()).equals(type))
            {
                reply.string(setField(object, field, text));
                return;
            }
        }
        throw new RequestException("The object has no field " + name);
    }

    private static String setElement(Object array, int index, String text) throws ValueParseException
    {
        Array.set(array, index, Values.parse(text, array.getClass().getComponentType()));
        return Values.describe(Array.get(array, index));
    }

    /** Sets a field, which is static where there is no owner. */
    static String setField(Object owner, Field field, String text) throws Exception
    {
        if (Reflection.isFinal(field))
        {
            throw new RequestException(field.getName() + " is final");
        }
        field.set(owner, Values.parse(text, field.getType()));
        return Values.describe(field.get(owner));
    }
}
