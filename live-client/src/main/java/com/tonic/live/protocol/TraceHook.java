package com.tonic.live.protocol;

/** The class whose static methods traced code calls. JStudio writes it and the agent gives it to the JVM as one of Java's own classes, as every class loader finds those. It passes each call on to the method handle in the static field that is named after the method. */
public final class TraceHook
{
    /** The internal name of the class. */
    public static final String CLASS_NAME = "java/lang/JStudioTrace";
    /** Called when a method begins. */
    public static final String STARTED = "started";
    /** Takes the class, name and descriptor of the method and its arguments. */
    public static final String STARTED_DESCRIPTOR = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;[Ljava/lang/Object;)V";
    /** Called when a method returns. */
    public static final String RETURNED = "returned";
    /** Takes the class, name and descriptor of the method and what it returns. */
    public static final String RETURNED_DESCRIPTOR = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V";
    /** Called when an exception ends a method. */
    public static final String THREW = "threw";
    /** Takes the class, name and descriptor of the method and the exception. */
    public static final String THREW_DESCRIPTOR = "(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Throwable;)V";

    private TraceHook()
    {
    }
}
