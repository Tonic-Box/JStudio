package com.tonic.live.protocol;

import lombok.Getter;

/** An asynchronous event from the agent: a runtime class load, calls of traced methods, or a VM death the client synthesizes when the connection drops. */
@Getter
public final class LiveEvent
{
    /** The kinds of live event. */
    public enum Kind
    {VM_DEATH, CLASS_LOADED, CALLS}

    private final Kind kind;
    /** The loaded class's internal name for a class-loaded event, empty when it was defined without one and otherwise; its bytes always tell it. */
    private final String className;
    /** The loaded class's bytes for a class-loaded event; null otherwise. */
    private final byte[] classBytes;
    /** What traced methods did, for an event of calls; null otherwise. */
    private final TracedCalls calls;

    private LiveEvent(Kind kind, String className, byte[] classBytes, TracedCalls calls)
    {
        this.kind = kind;
        this.className = className;
        this.classBytes = classBytes;
        this.calls = calls;
    }

    /**
     * Creates the event for a dropped connection.
     *
     * @return a VM death event
     */
    public static LiveEvent vmDeath()
    {
        return new LiveEvent(Kind.VM_DEATH, "", null, null);
    }

    /**
     * Creates the event for a runtime class load.
     *
     * @param internalName the loaded class's internal name
     * @param classBytes the class file bytes as loaded
     * @return a class-loaded event
     */
    public static LiveEvent classLoaded(String internalName, byte[] classBytes)
    {
        return new LiveEvent(Kind.CLASS_LOADED, internalName, classBytes, null);
    }

    /**
     * Creates the event for calls of traced methods.
     *
     * @param calls what the methods did
     * @return an event of calls
     */
    public static LiveEvent calls(TracedCalls calls)
    {
        return new LiveEvent(Kind.CALLS, "", null, calls);
    }

    @Override
    public String toString()
    {
        if (kind == Kind.VM_DEATH)
        {
            return "VM_DEATH";
        }
        if (kind == Kind.CALLS)
        {
            return "CALLS " + calls.getStarts().size() + " started, " + calls.getEnds().size() + " ended, " + calls.getLeftOut() + " left out";
        }
        return "CLASS_LOADED " + className + " (" + (classBytes == null ? 0 : classBytes.length) + " bytes)";
    }
}
