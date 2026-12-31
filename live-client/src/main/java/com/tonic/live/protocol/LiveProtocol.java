package com.tonic.live.protocol;

import java.util.Arrays;

/** The messages between JStudio and its agent. Each body is written and read by the type it is named after, or in the order given here; an empty request is not mentioned. */
public final class LiveProtocol
{

    private LiveProtocol()
    {
    }

    /** What both sides must agree on; raised with every change to a message. */
    public static final int VERSION = 2;

    /** The environment variable that hands the access token to an agent named on the command line, which others can read. */
    public static final String TOKEN_VARIABLE = "JSTUDIO_LIVE_TOKEN";

    /** The first message of each side: the agent sends its AgentInfo, JStudio answers with its half of the access token as a string. */
    public static final int MSG_HELLO = 0x01;

    /** Reply: a list of LoadedClass. */
    public static final int MSG_LIST_CLASSES = 0x02;

    /** Request: a list of internal names. Reply: a list of ClassBytes for the first of them, at least one, as many as fit into a message. */
    public static final int MSG_GET_CLASSES = 0x03;

    /** Request: string internal name, bytes class file. Reply: nothing. */
    public static final int MSG_REDEFINE_CLASS = 0x04;

    /** Request: bool on. Reply: nothing; while on, EVT_CLASS_LOADED is sent for each class that is loaded. */
    public static final int MSG_SET_CAPTURE_LOADS = 0x05;

    /** Reply: a list of ContentionEdge, one for each blocked thread. */
    public static final int MSG_GET_CONTENTION = 0x10;

    /** Request: i32 most frames of each thread. Reply: a list of ThreadStack. */
    public static final int MSG_GET_THREAD_STACKS = 0x11;

    /** Reply: a MetricsSnapshot. */
    public static final int MSG_GET_METRICS = 0x12;

    /** Request: string internal name. Reply: a list of StaticField. */
    public static final int MSG_GET_STATICS = 0x18;

    /** Request: string internal name, string field, string type descriptor or empty, string value. Reply: string new value. */
    public static final int MSG_SET_STATIC = 0x19;

    /** Request: string internal name. Reply: a list of StaticMethod. */
    public static final int MSG_LIST_STATIC_METHODS = 0x1A;

    /** Request: string internal name, string method, string descriptor, list of string arguments. Reply: a CodeResult. */
    public static final int MSG_INVOKE_STATIC = 0x1B;

    /** Request: list of ClassBytes with binary names, string binary name of the class to run, string internal name of the context class. Reply: a CodeResult. */
    public static final int MSG_EVAL = 0x1C;

    /** Request: i32 number of the MSG_EVAL or MSG_INVOKE_STATIC to interrupt. No reply of its own. */
    public static final int MSG_CANCEL = 0x1D;

    /** Request: string profile, i32 categories (JFR_CAT_*), i32 largest size in MB. Reply: nothing. */
    public static final int MSG_JFR_START = 0x20;

    /** Reply: string path of the recording, which ends. */
    public static final int MSG_JFR_STOP = 0x21;

    /** Reply: string path of a copy of the recording, which goes on. */
    public static final int MSG_JFR_SNAPSHOT = 0x22;

    /** Request: a ScanQuery. Reply: a ScanPage. */
    public static final int MSG_SCAN_FIRST = 0x30;

    /** Request: i32 comparator, string value, string upper value, i32 page size. Reply: a ScanPage. */
    public static final int MSG_SCAN_NEXT = 0x31;

    /** Request: bool pinned only, i32 page size. Reply: a ScanPage. */
    public static final int MSG_SCAN_READ = 0x32;

    /** Request: i64 location, string value. Reply: string new value. */
    public static final int MSG_SCAN_WRITE = 0x33;

    /** Request: i64 location, bool on, string value when on. Reply: nothing. */
    public static final int MSG_SCAN_FREEZE = 0x34;

    /** Request: i64 location, bool on. Reply: nothing. */
    public static final int MSG_SCAN_PIN = 0x35;

    /** Reply: nothing. */
    public static final int MSG_SCAN_CLEAR = 0x36;

    /** Request: string internal name, bool with subclasses, i32 most instances, i32 most objects to look at, bool from the dropbox. Reply: an InstancePage. */
    public static final int MSG_LIST_INSTANCES = 0x38;

    /** Request: i64 handle, i32 first element, i32 most elements. Reply: a FieldPage. */
    public static final int MSG_INSTANCE_FIELDS = 0x39;

    /** Request: i64 handle, string declaring class, string field or element, string type descriptor, string value. Reply: string new value. */
    public static final int MSG_SET_INSTANCE_FIELD = 0x3A;

    /** Request: bytes of the class traced code calls, i32 most calls of each method to report in a second, list of ClassBytes with the code that is to run. Reply: list of ClassBytes with the reason for each class that goes on as it is. */
    public static final int MSG_TRACE = 0x3C;

    /** Request: list of string internal names, the classes that are to run untraced again. Reply: empty. */
    public static final int MSG_UNTRACE = 0x3D;

    /** Event: a ClassBytes for a class that is being loaded. */
    public static final int EVT_CLASS_LOADED = 0x40;

    /** Event: a TracedCalls. */
    public static final int EVT_CALLS = 0x41;

    /** A reply in place of the expected one: string message. */
    public static final int MSG_ERROR = 0x7F;

    public static final int SCAN_INT = 0;
    public static final int SCAN_LONG = 1;
    public static final int SCAN_SHORT = 2;
    public static final int SCAN_BYTE = 3;
    public static final int SCAN_CHAR = 4;
    public static final int SCAN_FLOAT = 5;
    public static final int SCAN_DOUBLE = 6;
    public static final int SCAN_BOOLEAN = 7;
    public static final int SCAN_STRING = 8;

    /** Any numeric field; a match is recorded under its real type. */
    public static final int SCAN_NUMBER = 9;

    private static final String[] SCAN_DESCRIPTORS = {"I", "J", "S", "B", "C", "F", "D", "Z", "Ljava/lang/String;"};

    public static final int SCANKIND_EXACT = 0;
    public static final int SCANKIND_GREATER = 1;
    public static final int SCANKIND_LESS = 2;
    public static final int SCANKIND_BETWEEN = 3;

    /** Records every field of the type with its current value, for later narrowing. */
    public static final int SCANKIND_UNKNOWN = 4;

    public static final int CMP_EXACT = 0;
    public static final int CMP_CHANGED = 1;
    public static final int CMP_UNCHANGED = 2;
    public static final int CMP_INCREASED = 3;
    public static final int CMP_DECREASED = 4;
    public static final int CMP_INCREASED_BY = 5;
    public static final int CMP_DECREASED_BY = 6;
    public static final int CMP_GREATER = 7;
    public static final int CMP_LESS = 8;
    public static final int CMP_BETWEEN = 9;

    public static final int FLAG_PINNED = 1;
    public static final int FLAG_FROZEN = 1 << 1;
    public static final int FLAG_COLLECTED = 1 << 2;

    /** A final field, not editable. */
    public static final int STATIC_READONLY = 0;

    /** A primitive field, editable as parsed text. */
    public static final int STATIC_PRIMITIVE = 1;

    /** A String or boxed field, editable as parsed text or null. */
    public static final int STATIC_STRING = 2;

    /** An object field, which can only be set to null. */
    public static final int STATIC_REFERENCE = 3;

    /** The agent can drive Flight Recorder through the MSG_JFR_* messages. */
    public static final int CAP_JFR = 1;

    /** Execution sampling. */
    public static final int JFR_CAT_CPU = 1;

    /** Object allocation. */
    public static final int JFR_CAT_ALLOC = 1 << 1;

    /** Monitor and park contention. */
    public static final int JFR_CAT_LOCKS = 1 << 2;

    /** Thrown exceptions and errors. */
    public static final int JFR_CAT_EXCEPTIONS = 1 << 3;

    /**
     * Names the type of value a scan looks for.
     *
     * @param scanType one of the SCAN_ constants
     * @return the type's descriptor, or null for SCAN_NUMBER, which stands for several
     */
    public static String scanDescriptor(int scanType)
    {
        return scanType < SCAN_DESCRIPTORS.length ? SCAN_DESCRIPTORS[scanType] : null;
    }

    /**
     * Finds the scan for values of a type.
     *
     * @param descriptor the type's descriptor
     * @return one of the SCAN_ constants, or -1 when values of the type cannot be looked for
     */
    public static int scanTypeOf(String descriptor)
    {
        return Arrays.asList(SCAN_DESCRIPTORS).indexOf(descriptor);
    }
}
