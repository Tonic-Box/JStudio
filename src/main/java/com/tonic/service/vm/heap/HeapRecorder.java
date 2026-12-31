package com.tonic.service.vm.heap;

import com.tonic.service.vm.RunListener;
import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.heap.model.HeapLocation;
import com.tonic.service.vm.heap.model.HeapObject;
import com.tonic.service.vm.heap.model.HeapWrite;
import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.parser.MethodEntry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;

/** Records what one run does to the heap: the objects it allocates and, if wanted, the writes to them. It is read once the run has ended. */
public final class HeapRecorder implements RunListener
{

    private static final int MOST_EVENTS = 500_000;

    private final boolean recordsWrites;
    private final int frames;
    private final Map<ObjectInstance, HeapObject> objects = new IdentityHashMap<>();
    private final Map<String, List<HeapObject>> byClass = new HashMap<>();
    @Getter
    private VmInstance machine;
    @Getter
    private int writeCount;
    @Getter
    private boolean cut;
    private long instruction;

    /**
     * Creates a recorder for one run.
     *
     * @param recordsWrites whether writes to fields and array elements are recorded
     * @param frames how many running methods are recorded for each event, 0 for none
     */
    public HeapRecorder(boolean recordsWrites, int frames)
    {
        this.recordsWrites = recordsWrites;
        this.frames = frames;
    }

    @Override
    public void onStart(VmInstance machine, MethodEntry method)
    {
        this.machine = machine;
    }

    @Override
    public boolean observesInstructions()
    {
        return true;
    }

    @Override
    public void onInstruction(MethodEntry method, int offset, int depth)
    {
        instruction++;
    }

    @Override
    public void onAllocation(ObjectInstance instance)
    {
        if (hasRoom())
        {
            HeapObject object = new HeapObject(instance, instruction, locate());
            objects.put(instance, object);
            byClass.computeIfAbsent(object.getClassName(), name -> new ArrayList<>()).add(object);
        }
    }

    @Override
    public void onFieldWrite(ObjectInstance object, String owner, String name, String descriptor, Object oldValue, Object newValue)
    {
        recordWrite(object, name, oldValue, newValue);
    }

    @Override
    public void onArrayWrite(ArrayInstance array, int index, Object oldValue, Object newValue)
    {
        recordWrite(array, "[" + index + "]", oldValue, newValue);
    }

    private void recordWrite(ObjectInstance instance, String target, Object oldValue, Object newValue)
    {
        HeapObject object = recordsWrites ? objects.get(instance) : null;
        if (object != null && hasRoom())
        {
            object.getWrites().add(new HeapWrite(target, oldValue, newValue, instruction, locate()));
            writeCount++;
        }
    }

    private boolean hasRoom()
    {
        cut |= objects.size() + writeCount >= MOST_EVENTS;
        return !cut;
    }

    private HeapLocation locate()
    {
        List<FrameView> running = frames == 0 ? List.of() : machine.getVm().getCallStack();
        if (running.isEmpty())
        {
            return null;
        }
        List<HeapLocation.Frame> recorded = new ArrayList<>();
        for (FrameView frame : running.subList(0, Math.min(frames, running.size())))
        {
            MethodEntry method = frame.getMethod();
            recorded.add(new HeapLocation.Frame(method.getOwnerName(), method.getName(), method.getDesc(), frame.getOffset(), frame.getLineNumber()));
        }
        return new HeapLocation(recorded);
    }

    /**
     * Counts the recorded objects.
     *
     * @return the number of objects of all classes
     */
    public int getObjectCount()
    {
        return objects.size();
    }

    /**
     * Counts the recorded objects of each class.
     *
     * @return the number by internal class name
     */
    public Map<String, Integer> getClassCounts()
    {
        Map<String, Integer> counts = new TreeMap<>();
        byClass.forEach((name, instances) -> counts.put(name, instances.size()));
        return counts;
    }

    /**
     * Lists the recorded objects of a class.
     *
     * @param className the internal name
     * @return the objects in the order they were allocated
     */
    public List<HeapObject> getObjects(String className)
    {
        return byClass.getOrDefault(className, List.of());
    }
}
