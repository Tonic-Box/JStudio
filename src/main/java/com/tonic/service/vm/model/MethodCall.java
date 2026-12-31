package com.tonic.service.vm.model;

import lombok.Getter;
import lombok.Setter;

/** One call recorded while tracing a VM run: the target method, its arguments and depth, and its return value, timing and whether it threw. */
@Getter
public class MethodCall
{

    private final String ownerClass;
    private final String methodName;
    private final String descriptor;
    private final Object[] arguments;
    private final boolean staticMethod;
    private final int depth;
    @Setter
    private Object returnValue;
    @Setter
    private long startTimeNanos;
    @Setter
    private long endTimeNanos;
    @Setter
    private boolean exceptional;
    @Setter
    private String thrownClass;

    /**
     * Creates a call record whose start time is now.
     *
     * @param ownerClass the owner's internal name, with slashes
     * @param methodName the method name
     * @param descriptor the method descriptor
     * @param arguments the argument values, copied; null for none
     * @param isStatic whether the method is static
     * @param depth the call depth, zero for the traced method
     */
    public MethodCall(String ownerClass, String methodName, String descriptor, Object[] arguments, boolean isStatic, int depth)
    {
        this.ownerClass = ownerClass;
        this.methodName = methodName;
        this.descriptor = descriptor;
        this.arguments = arguments != null ? arguments.clone() : new Object[0];
        this.staticMethod = isStatic;
        this.depth = depth;
        this.startTimeNanos = System.nanoTime();
    }

    /**
     * Copies the argument values.
     *
     * @return a copy of the arguments
     */
    public Object[] getArguments()
    {
        return arguments.clone();
    }

    /**
     * Computes how long the call ran.
     *
     * @return the end time minus the start time in nanoseconds; meaningless until the end time is set
     */
    public long getDurationNanos()
    {
        return endTimeNanos - startTimeNanos;
    }

    /**
     * Strips the package from the owner's name.
     *
     * @return the owner's simple name
     */
    public String getSimpleOwnerName()
    {
        int lastSlash = ownerClass.lastIndexOf('/');
        return lastSlash >= 0 ? ownerClass.substring(lastSlash + 1) : ownerClass;
    }

    /**
     * Tells whether the method returns nothing.
     *
     * @return true for void
     */
    public boolean isVoid()
    {
        return descriptor.endsWith(")V");
    }

    /**
     * Builds a short signature without parameter types.
     *
     * @return the simple owner name and method name followed by empty parentheses
     */
    public String getShortSignature()
    {
        return getSimpleOwnerName() + "." + methodName + "()";
    }
}
