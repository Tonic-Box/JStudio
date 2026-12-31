package com.tonic.live.agent;

import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.ScanLocation;
import com.tonic.live.protocol.ScanPage;
import com.tonic.live.protocol.ScanQuery;
import com.tonic.live.protocol.WalkEnd;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import com.tonic.live.value.ValueParseException;
import com.tonic.live.value.ValueParser;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/** Looks for values in the target's fields and arrays, narrows what was found scan by scan, and holds values in place. */
final class ValueScan
{

    private static final long FREEZE_MILLIS = 80;

    /** The primitive type and the class that wraps it for each SCAN_ constant. */
    private static final List<Set<Class<?>>> TYPES = List.of(Set.of(int.class, Integer.class), Set.of(long.class, Long.class), Set.of(short.class, Short.class), Set.of(byte.class, Byte.class), Set.of(char.class, Character.class), Set.of(float.class, Float.class), Set.of(double.class, Double.class), Set.of(boolean.class, Boolean.class), Set.of(String.class));
    private static final Set<Integer> NUMBERS = Set.of(LiveProtocol.SCAN_INT, LiveProtocol.SCAN_LONG, LiveProtocol.SCAN_SHORT, LiveProtocol.SCAN_BYTE, LiveProtocol.SCAN_FLOAT, LiveProtocol.SCAN_DOUBLE);
    private static final Set<Integer> NEED_NO_VALUE = Set.of(LiveProtocol.CMP_CHANGED, LiveProtocol.CMP_UNCHANGED, LiveProtocol.CMP_INCREASED, LiveProtocol.CMP_DECREASED);

    private final LoadedClasses classes;
    private final Map<Long, Place> found = new LinkedHashMap<>();
    private final Map<Long, Place> pinned = new LinkedHashMap<>();
    private final Map<Place, Object> frozen = new ConcurrentHashMap<>();
    private ScheduledExecutorService freezer;
    private WalkEnd end = WalkEnd.COMPLETE;
    private int scanType;
    private long lastId;

    ValueScan(LoadedClasses classes)
    {
        this.classes = classes;
    }

    void register(Map<Integer, RequestHandler> handlers)
    {
        handlers.put(LiveProtocol.MSG_SCAN_FIRST, this::first);
        handlers.put(LiveProtocol.MSG_SCAN_NEXT, this::next);
        handlers.put(LiveProtocol.MSG_SCAN_READ, (request, reply) -> writePage(request.bool() ? pinned.values() : found.values(), request.i32(), reply));
        handlers.put(LiveProtocol.MSG_SCAN_WRITE, this::write);
        handlers.put(LiveProtocol.MSG_SCAN_FREEZE, this::freeze);
        handlers.put(LiveProtocol.MSG_SCAN_PIN, this::pin);
        handlers.put(LiveProtocol.MSG_SCAN_CLEAR, (request, reply) -> clear());
    }

    void close()
    {
        clear();
        if (freezer != null)
        {
            freezer.shutdownNow();
        }
    }

    private void clear()
    {
        found.clear();
        pinned.clear();
        frozen.clear();
    }

    private void first(WireReader request, WireWriter reply) throws Exception
    {
        ScanQuery query = ScanQuery.read(request);
        Object[] parked = query.isFromDropbox() ? DropBox.take() : new Object[0];
        Finder finder = new Finder(query);
        clear();
        scanType = query.getValueType();
        HeapWalk walk = new HeapWalk(finder, query.getMaxVisited());
        if (!query.isDropboxOnly())
        {
            walk.addRoots(classes.all().filter(type -> type.getName().replace('.', '/').startsWith(query.getPackagePrefix())));
        }
        Arrays.stream(parked).forEach(walk::add);
        end = walk.run();
        writePage(found.values(), query.getPageSize(), reply);
    }

    /** Keeps the places whose values are asked for. */
    private final class Finder implements HeapWalk.Visitor
    {
        private final ScanQuery query;
        private final Set<Class<?>> types;
        private final Object lower;
        private final Object upper;

        private Finder(ScanQuery query) throws ValueParseException, RequestException
        {
            this.query = query;
            int kind = query.getScanKind();
            types = query.getValueType() == LiveProtocol.SCAN_NUMBER ? NUMBERS.stream().flatMap(number -> TYPES.get(number).stream()).collect(Collectors.toSet()) : TYPES.get(query.getValueType());
            requireOrder(query.getValueType(), kind != LiveProtocol.SCANKIND_EXACT && kind != LiveProtocol.SCANKIND_UNKNOWN);
            lower = kind == LiveProtocol.SCANKIND_UNKNOWN ? null : parse(query.getValue(), query.getValueType());
            upper = kind == LiveProtocol.SCANKIND_BETWEEN ? parse(query.getUpperValue(), query.getValueType()) : null;
        }

        @Override
        public void object(Object object)
        {
        }

        @Override
        public boolean wants(Class<?> primitive)
        {
            return types.contains(primitive);
        }

        @Override
        public void value(Object owner, Field field, int index, Object value)
        {
            Class<?> declaring = field == null ? owner.getClass() : field.getDeclaringClass();
            if (isFull() || !types.contains(value.getClass()) || !matches(value) || query.isUserClassesOnly() && (field == null || Reflection.isPlatform(declaring)))
            {
                return;
            }
            Place place = new Place(++lastId, owner, field, index, value);
            found.put(place.getId(), place);
        }

        private boolean matches(Object value)
        {
            switch (query.getScanKind())
            {
                case LiveProtocol.SCANKIND_EXACT:
                    return Numbers.equal(value, lower);
                case LiveProtocol.SCANKIND_GREATER:
                    return Numbers.compare(value, lower) > 0;
                case LiveProtocol.SCANKIND_LESS:
                    return Numbers.compare(value, lower) < 0;
                case LiveProtocol.SCANKIND_BETWEEN:
                    return Numbers.compare(value, lower) >= 0 && Numbers.compare(value, upper) <= 0;
                default:
                    return true;
            }
        }

        @Override
        public boolean isFull()
        {
            return found.size() >= query.getMaxMatches();
        }
    }

    private static Object parse(String text, int type) throws ValueParseException
    {
        String descriptor = LiveProtocol.scanDescriptor(type);
        Object value = descriptor == null ? ValueParser.parseLiteral(text) : ValueParser.parse(text, descriptor);
        if (descriptor == null && !(value instanceof Number))
        {
            throw new ValueParseException("'" + text + "' is not a number");
        }
        return value;
    }

    private static void requireOrder(int type, boolean needed) throws RequestException
    {
        if (needed && (type == LiveProtocol.SCAN_STRING || type == LiveProtocol.SCAN_BOOLEAN))
        {
            throw new RequestException("Text and booleans can only be equal, changed or unchanged");
        }
    }

    private void next(WireReader request, WireWriter reply) throws Exception
    {
        int comparator = request.i32();
        boolean needsValue = !NEED_NO_VALUE.contains(comparator);
        String value = request.string();
        String upperValue = request.string();
        requireOrder(scanType, comparator != LiveProtocol.CMP_EXACT && comparator != LiveProtocol.CMP_CHANGED && comparator != LiveProtocol.CMP_UNCHANGED);
        Object lower = needsValue ? parse(value, scanType) : null;
        Object upper = comparator == LiveProtocol.CMP_BETWEEN ? parse(upperValue, scanType) : null;
        found.values().removeIf(place -> !remains(place, comparator, lower, upper));
        writePage(found.values(), request.i32(), reply);
    }

    private static boolean remains(Place place, int comparator, Object lower, Object upper)
    {
        Object last = place.getLast();
        Object value = place.read();
        if (value == null || last.getClass() != value.getClass() || !compare(comparator, value, last, lower, upper))
        {
            return false;
        }
        place.setLast(value);
        return true;
    }

    private static boolean compare(int comparator, Object value, Object last, Object lower, Object upper)
    {
        switch (comparator)
        {
            case LiveProtocol.CMP_EXACT:
                return Numbers.equal(value, lower);
            case LiveProtocol.CMP_CHANGED:
                return !Numbers.equal(value, last);
            case LiveProtocol.CMP_UNCHANGED:
                return Numbers.equal(value, last);
            case LiveProtocol.CMP_INCREASED:
                return Numbers.compare(value, last) > 0;
            case LiveProtocol.CMP_DECREASED:
                return Numbers.compare(value, last) < 0;
            case LiveProtocol.CMP_INCREASED_BY:
                return Numbers.compare(value, Numbers.add(last, lower)) == 0;
            case LiveProtocol.CMP_DECREASED_BY:
                return Numbers.compare(last, Numbers.add(value, lower)) == 0;
            case LiveProtocol.CMP_GREATER:
                return Numbers.compare(value, lower) > 0;
            case LiveProtocol.CMP_LESS:
                return Numbers.compare(value, lower) < 0;
            default:
                return Numbers.compare(value, lower) >= 0 && Numbers.compare(value, upper) <= 0;
        }
    }

    private void writePage(Collection<Place> places, int size, WireWriter reply)
    {
        List<ScanLocation> locations = places.stream().limit(size).map(place -> place.describe(pinned.containsKey(place.getId()), frozen.containsKey(place))).collect(Collectors.toList());
        new ScanPage(places.size(), end, locations).write(reply);
    }

    private Place find(long id) throws RequestException
    {
        Place place = found.getOrDefault(id, pinned.get(id));
        if (place == null)
        {
            throw new RequestException("This place is no longer among the results");
        }
        return place;
    }

    private void write(WireReader request, WireWriter reply) throws Exception
    {
        Place place = find(request.i64());
        Object value = place.parse(request.string());
        place.write(value);
        frozen.computeIfPresent(place, (held, old) -> value);
        reply.string(Values.describe(place.read()));
    }

    private void freeze(WireReader request, WireWriter reply) throws Exception
    {
        Place place = find(request.i64());
        if (!request.bool())
        {
            frozen.remove(place);
            return;
        }
        Object value = place.parse(request.string());
        place.write(value);
        pinned.putIfAbsent(place.getId(), place);
        frozen.put(place, value);
        if (freezer == null)
        {
            freezer = Executors.newSingleThreadScheduledExecutor(task -> AgentConnection.thread(task, "-freeze"));
            freezer.scheduleAtFixedRate(this::holdFrozen, FREEZE_MILLIS, FREEZE_MILLIS, TimeUnit.MILLISECONDS);
        }
    }

    private void holdFrozen()
    {
        frozen.forEach((place, value) ->
        {
            if (!place.hold(value))
            {
                frozen.remove(place);
            }
        });
    }

    private void pin(WireReader request, WireWriter reply) throws Exception
    {
        Place place = find(request.i64());
        if (request.bool())
        {
            pinned.putIfAbsent(place.getId(), place);
            return;
        }
        pinned.remove(place.getId());
        frozen.remove(place);
    }
}
