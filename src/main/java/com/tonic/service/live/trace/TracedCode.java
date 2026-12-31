package com.tonic.service.live.trace;

import com.tonic.service.live.RunningCode;
import com.tonic.yabr.parser.MethodEntry;
import java.util.NavigableMap;
import java.util.TreeMap;
import lombok.Getter;

/** The code of a traced method, which has calls of the trace hook between its own instructions. */
public final class TracedCode
{
    /** The bytecode of the method while it is not traced. */
    @Getter
    private final byte[] ownCode;
    private final MethodEntry traced;
    private final NavigableMap<Integer, Integer> tracedOffsets;
    private final NavigableMap<Integer, Integer> ownOffsets = new TreeMap<>();

    TracedCode(byte[] ownCode, MethodEntry traced, NavigableMap<Integer, Integer> tracedOffsets)
    {
        this.ownCode = ownCode;
        this.traced = traced;
        this.tracedOffsets = tracedOffsets;
        tracedOffsets.forEach((own, now) -> ownOffsets.put(now, own));
    }

    byte[] getTracedCode()
    {
        return traced.getCodeAttribute().getCode();
    }

    boolean isRunAs(byte[] running)
    {
        return RunningCode.is(traced, running);
    }

    /**
     * Follows an instruction of the method into the traced code.
     *
     * @param ownOffset where the instruction is in the method
     * @return where it is in the traced code, or -1 if no instruction is there
     */
    public int toTraced(int ownOffset)
    {
        return tracedOffsets.getOrDefault(ownOffset, -1);
    }

    /**
     * Tells the instructions of the method from those that were added.
     *
     * @param offset an instruction of the traced code
     * @return true if the method has it too
     */
    public boolean isOwn(int offset)
    {
        return ownOffsets.containsKey(offset);
    }

    /**
     * Follows an instruction of the traced code into the method.
     *
     * @param offset an instruction of the traced code
     * @return where it is in the method, or where the one is that an added one comes before
     */
    public int toOwn(int offset)
    {
        Integer next = ownOffsets.ceilingKey(offset);
        return ownOffsets.get(next != null ? next : ownOffsets.lastKey());
    }
}
