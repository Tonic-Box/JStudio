package com.tonic.ui.vm.heap;

import com.tonic.yabr.analysis.execution.vm.ArrayInstance;
import com.tonic.yabr.analysis.execution.vm.FrameView;
import com.tonic.yabr.analysis.execution.vm.ObjectInstance;
import com.tonic.yabr.analysis.execution.vm.Vm;
import com.tonic.yabr.analysis.execution.vm.VmListener;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.vm.VmRun;
import com.tonic.ui.vm.heap.model.AllocationEvent;
import com.tonic.ui.vm.heap.model.MutationEvent;
import com.tonic.ui.vm.heap.model.ProvenanceInfo;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

/** The VM listener that feeds a heap forensics tracker: it records allocations and field and array writes with their provenance. */
public class HeapForensicsListener implements VmListener
{

    private final HeapForensicsTracker tracker;

    @Getter
    private int provenanceDepth = 1;
    @Getter
    @Setter
    private boolean trackMutations = true;

    private Vm vm;
    @Getter
    private volatile long instructionCount = 0;

    /**
     * Creates a listener that records into a tracker.
     *
     * @param tracker the tracker to record into
     */
    public HeapForensicsListener(HeapForensicsTracker tracker)
    {
        this.tracker = tracker;
    }

    /**
     * Sets how many frames of provenance to capture: 0 for none, 1 for the current frame only, more to add callers.
     *
     * @param depth the frame count, clamped to 0 through 10
     */
    public void setProvenanceDepth(int depth)
    {
        this.provenanceDepth = Math.max(0, Math.min(depth, 10));
    }

    /**
     * Begins recording a run.
     *
     * @param vm the machine the run happens in
     * @param entryPoint the method that is run
     */
    public void onExecutionStart(Vm vm, MethodEntry entryPoint)
    {
        this.vm = vm;
        ConsoleLogService.getInstance().debug("[HeapForensics] === START: " + entryPoint.getOwnerName() + "." + entryPoint.getName() + " ===");
        instructionCount = 0;
        tracker.onExecutionStart();
    }

    /**
     * Ends recording a run.
     *
     * @param run how the run ended
     */
    public void onExecutionEnd(VmRun run)
    {
        ConsoleLogService.getInstance().debug("[HeapForensics] === END: instructions=" + instructionCount + ", allocations=" + tracker.getTotalAllocationCount() + ", result=" + run.getOutcome() + " ===");
        if (!run.isSuccess())
        {
            ConsoleLogService.getInstance().error("[HeapForensics] " + run.getFailure());
        }
        tracker.onExecutionEnd(instructionCount);
    }

    @Override
    public boolean observesInstructions()
    {
        return true;
    }

    @Override
    public void onInstruction(MethodEntry method, int offset, int depth)
    {
        instructionCount++;
    }

    @Override
    public void onAllocation(ObjectInstance object)
    {
        AllocationEvent.Builder event = AllocationEvent.builder()
                .objectId(object.getIdentityHashCode())
                .instructionCount(instructionCount)
                .provenance(captureProvenance());
        if (object instanceof ArrayInstance)
        {
            ArrayInstance array = (ArrayInstance) object;
            event.className(array.getComponentType() + "[]")
                    .opcode(currentOpcode())
                    .arrayLength(array.getLength());
        }
        else
        {
            event.className(object.getClassName()).opcode(0xBB);
        }
        tracker.recordAllocation(event.build(), object);
    }

    @Override
    public void onFieldWrite(ObjectInstance object, String owner, String fieldName, String descriptor, Object oldValue, Object newValue)
    {
        if (!trackMutations || object == null)
        {
            return;
        }

        tracker.recordMutation(MutationEvent.builder()
                .objectId(object.getIdentityHashCode())
                .fieldOwner(owner)
                .fieldName(fieldName)
                .fieldDescriptor(descriptor)
                .oldValue(oldValue)
                .newValue(newValue)
                .instructionCount(instructionCount)
                .opcode(0xB5)
                .provenance(captureProvenance())
                .build());
    }

    @Override
    public void onArrayWrite(ArrayInstance array, int index, Object oldValue, Object newValue)
    {
        if (!trackMutations)
        {
            return;
        }

        tracker.recordMutation(MutationEvent.builder()
                .objectId(array.getIdentityHashCode())
                .fieldOwner(array.getComponentType() + "[]")
                .fieldName("[" + index + "]")
                .fieldDescriptor(array.getComponentType())
                .oldValue(oldValue)
                .newValue(newValue)
                .instructionCount(instructionCount)
                .mutationType(MutationEvent.MutationType.forArrayStore(array.getComponentType()))
                .provenance(captureProvenance())
                .build());
    }

    private ProvenanceInfo captureProvenance()
    {
        if (provenanceDepth == 0)
        {
            return null;
        }

        List<FrameView> frames = vm.getCallStack();
        FrameView current = frames.get(0);
        MethodEntry method = current.getMethod();
        ProvenanceInfo.Builder builder = ProvenanceInfo.builder()
                .className(method.getOwnerName())
                .methodName(method.getName())
                .descriptor(method.getDesc())
                .methodSignature(method.getOwnerName() + "." + method.getName() + method.getDesc())
                .pc(current.getOffset())
                .lineNumber(current.getLineNumber());

        if (provenanceDepth > 1)
        {
            List<ProvenanceInfo.StackFrameInfo> callers = new ArrayList<>();
            for (FrameView frame : frames.subList(1, Math.min(frames.size(), provenanceDepth)))
            {
                MethodEntry caller = frame.getMethod();
                callers.add(new ProvenanceInfo.StackFrameInfo(caller.getOwnerName(), caller.getName(), caller.getDesc(), frame.getOffset(), frame.getLineNumber()));
            }
            builder.callStack(callers);
        }

        return builder.build();
    }

    private int currentOpcode()
    {
        FrameView current = vm.getCallStack().get(0);
        return current.getMethod().getCodeAttribute().getCode()[current.getOffset()] & 0xFF;
    }

    /** Clears the instruction count. */
    public void reset()
    {
        instructionCount = 0;
    }
}
