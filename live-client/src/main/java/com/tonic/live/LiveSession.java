package com.tonic.live;

import com.tonic.live.protocol.AgentInfo;
import com.tonic.live.protocol.ClassBytes;
import com.tonic.live.protocol.ContentionEdge;
import com.tonic.live.protocol.FieldPage;
import com.tonic.live.protocol.InstancePage;
import com.tonic.live.protocol.LiveEvent;
import com.tonic.live.protocol.LiveProtocol;
import com.tonic.live.protocol.LoadedClass;
import com.tonic.live.protocol.MetricsSnapshot;
import com.tonic.live.protocol.ScanPage;
import com.tonic.live.protocol.ScanQuery;
import com.tonic.live.protocol.StaticField;
import com.tonic.live.protocol.StaticMethod;
import com.tonic.live.protocol.ThreadStack;
import com.tonic.live.protocol.WireReader;
import com.tonic.live.protocol.WireWriter;
import java.io.Closeable;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import lombok.Getter;

/** A live session with one target JVM. Several threads may use it; the agent works through ordinary requests one at a time and runs code beside them. Values are typed and shown as in Java source. Each method throws an IOException with the agent's reason when it cannot do what is asked, or when the connection has ended. */
public final class LiveSession implements Closeable
{

    private static final int CLASSES_AT_ONCE = 256;
    private static final int CONNECT_SECONDS = 10;

    @Getter
    private final String pid;
    @Getter
    private final AgentInfo info;
    private final LiveConnection connection;

    LiveSession(String pid, AgentInfo info, LiveConnection connection)
    {
        this.pid = pid;
        this.info = info;
        this.connection = connection;
    }

    /**
     * Loads the agent into a running JVM and waits for it to connect.
     *
     * @param pid the target process id
     * @param agentJarPath the agent jar's path
     * @return the session
     * @throws Exception if the JVM refuses the agent or the agent does not connect
     */
    public static LiveSession attach(String pid, String agentJarPath) throws Exception
    {
        try (AgentListener listener = AgentListener.open())
        {
            AttachLauncher.loadAgent(pid, agentJarPath, "port=" + listener.getPort() + ",token=" + listener.getToken());
            return listener.accept(pid, CONNECT_SECONDS);
        }
    }

    /**
     * Registers a listener for class loads, calls of traced methods and the end of the connection; it is called on one background thread.
     *
     * @param listener the listener
     */
    public void addEventListener(Consumer<LiveEvent> listener)
    {
        connection.addEventListener(listener);
    }

    /**
     * Unregisters a listener.
     *
     * @param listener the listener
     */
    public void removeEventListener(Consumer<LiveEvent> listener)
    {
        connection.removeEventListener(listener);
    }

    private static Consumer<WireWriter> name(String internalName)
    {
        return to -> to.string(internalName);
    }

    private static Consumer<WireWriter> nothing()
    {
        return to ->
        {
        };
    }

    private void tell(int type, Consumer<WireWriter> body) throws IOException
    {
        connection.request(type, body, from -> null);
    }

    /**
     * Lists the loaded classes, each name once, without the classes the JVM hides.
     *
     * @return the classes
     */
    public List<LoadedClass> listClasses() throws IOException
    {
        return connection.request(LiveProtocol.MSG_LIST_CLASSES, nothing(), from -> from.list(LoadedClass::read));
    }

    /**
     * Fetches the current bytecode of loaded classes. Interrupting the thread ends it.
     *
     * @param internalNames the classes' internal names
     * @param received receives them part by part, in the order asked for
     */
    public void fetchClasses(List<String> internalNames, Consumer<List<ClassBytes>> received) throws IOException
    {
        int done = 0;
        while (done < internalNames.size())
        {
            List<String> next = internalNames.subList(done, Math.min(internalNames.size(), done + CLASSES_AT_ONCE));
            List<ClassBytes> classes = connection.request(LiveProtocol.MSG_GET_CLASSES, to -> to.list(next, (name, item) -> item.string(name)), from -> from.list(ClassBytes::read));
            received.accept(classes);
            done += classes.size();
        }
    }

    /**
     * Fetches the current bytecode of one loaded class.
     *
     * @param internalName the class's internal name
     * @return the class file
     */
    public byte[] fetchClassBytes(String internalName) throws IOException
    {
        List<ClassBytes> classes = connection.request(LiveProtocol.MSG_GET_CLASSES, to -> to.list(List.of(internalName), (name, item) -> item.string(name)), from -> from.list(ClassBytes::read));
        ClassBytes only = classes.get(0);
        if (only.getError() != null)
        {
            throw new IOException(only.getError());
        }
        return only.getBytes();
    }

    /**
     * Replaces a class's bytecode in the target.
     *
     * @param internalName the class's internal name
     * @param classBytes the new class file
     */
    public void redefineClass(String internalName, byte[] classBytes) throws IOException
    {
        tell(LiveProtocol.MSG_REDEFINE_CLASS, to -> to.string(internalName).bytes(classBytes));
    }

    /**
     * Runs classes with code that calls the trace hook, until they are untraced or the session ends. What it reports comes as events. Reading a class still gives its own code.
     *
     * @param hook the class file of the trace hook
     * @param mostInSecond the most calls of each method to report in a second
     * @param classes the classes with the code that is to run
     * @return those that go on as they are, with the reason
     */
    public List<ClassBytes> trace(byte[] hook, int mostInSecond, List<ClassBytes> classes) throws IOException
    {
        return connection.request(LiveProtocol.MSG_TRACE, to -> to.bytes(hook).i32(mostInSecond).list(classes, ClassBytes::write), from -> from.list(ClassBytes::read));
    }

    /**
     * Lets traced classes run their own code again.
     *
     * @param internalNames their internal names
     */
    public void untrace(List<String> internalNames) throws IOException
    {
        tell(LiveProtocol.MSG_UNTRACE, to -> to.list(internalNames, (name, item) -> item.string(name)));
    }

    /**
     * Turns the events for classes that are being loaded on or off.
     *
     * @param on whether to send them
     */
    public void setCaptureLoads(boolean on) throws IOException
    {
        tell(LiveProtocol.MSG_SET_CAPTURE_LOADS, to -> to.bool(on));
    }

    /**
     * Lists which thread waits for which other one.
     *
     * @return one entry for each blocked thread
     */
    public List<ContentionEdge> getContention() throws IOException
    {
        return connection.request(LiveProtocol.MSG_GET_CONTENTION, nothing(), from -> from.list(ContentionEdge::read));
    }

    /**
     * Lists the threads with their stacks.
     *
     * @param maxFrames the most frames of each thread
     * @return the threads
     */
    public List<ThreadStack> getThreadStacks(int maxFrames) throws IOException
    {
        return connection.request(LiveProtocol.MSG_GET_THREAD_STACKS, to -> to.i32(maxFrames), from -> from.list(ThreadStack::read));
    }

    /** @return the memory, collector, CPU, thread and class numbers of this moment */
    public MetricsSnapshot getMetrics() throws IOException
    {
        return connection.request(LiveProtocol.MSG_GET_METRICS, nothing(), MetricsSnapshot::read);
    }

    /** @return whether the target's Java has Flight Recorder */
    public boolean supportsJfr()
    {
        return (info.getCapabilities() & LiveProtocol.CAP_JFR) != 0;
    }

    /**
     * Starts the session's one Flight Recorder recording.
     *
     * @param profile the name of the settings to start from, such as profile
     * @param categoryMask the JFR_CAT_ bits of the events to record
     * @param maxSizeMb the largest size in megabytes, or 0 for no limit
     */
    public void startRecording(String profile, int categoryMask, int maxSizeMb) throws IOException
    {
        tell(LiveProtocol.MSG_JFR_START, to -> to.string(profile).i32(categoryMask).i32(maxSizeMb));
    }

    /**
     * Ends the recording and writes it to a file, which the caller deletes.
     *
     * @return the file's path
     */
    public String stopRecording() throws IOException
    {
        return connection.request(LiveProtocol.MSG_JFR_STOP, nothing(), WireReader::string);
    }

    /**
     * Writes what was recorded so far to a file, which the caller deletes; the recording goes on.
     *
     * @return the file's path
     */
    public String snapshotRecording() throws IOException
    {
        return connection.request(LiveProtocol.MSG_JFR_SNAPSHOT, nothing(), WireReader::string);
    }

    /**
     * Reads the static fields of a class.
     *
     * @param internalName the class's internal name
     * @return the fields with their values
     */
    public List<StaticField> getStatics(String internalName) throws IOException
    {
        return connection.request(LiveProtocol.MSG_GET_STATICS, name(internalName), from -> from.list(StaticField::read));
    }

    /**
     * Sets a static field.
     *
     * @param internalName the declaring class's internal name
     * @param field the field's name
     * @param typeDesc the field's descriptor, or empty for the first field of the name
     * @param value the new value as typed
     * @return the value the field has now
     */
    public String setStatic(String internalName, String field, String typeDesc, String value) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SET_STATIC, to -> to.string(internalName).string(field).string(typeDesc).string(value), WireReader::string);
    }

    /**
     * Lists the static methods of a class.
     *
     * @param internalName the class's internal name
     * @return the methods
     */
    public List<StaticMethod> listStaticMethods(String internalName) throws IOException
    {
        return connection.request(LiveProtocol.MSG_LIST_STATIC_METHODS, name(internalName), from -> from.list(StaticMethod::read));
    }

    /**
     * Starts a static method.
     *
     * @param internalName the declaring class's internal name
     * @param method the method's name
     * @param desc the method's descriptor
     * @param args the arguments as typed
     * @return the running call
     */
    public RemoteCall invokeStatic(String internalName, String method, String desc, List<String> args) throws IOException
    {
        return new RemoteCall(connection.start(LiveProtocol.MSG_INVOKE_STATIC, to -> to.string(internalName).string(method).string(desc).list(args, (arg, item) -> item.string(arg))));
    }

    /**
     * Defines classes in a class loader of their own and starts the static run method of one of them.
     *
     * @param classes the class files by binary name
     * @param mainBinaryName the class whose run method is called
     * @param contextClass the internal name of the loaded class whose class loader finds the others, or empty for the application's
     * @return the running call
     */
    public RemoteCall eval(Map<String, byte[]> classes, String mainBinaryName, String contextClass) throws IOException
    {
        List<ClassBytes> files = classes.entrySet().stream().map(entry -> ClassBytes.of(entry.getKey(), entry.getValue())).collect(Collectors.toList());
        return new RemoteCall(connection.start(LiveProtocol.MSG_EVAL, to -> to.list(files, ClassBytes::write).string(mainBinaryName).string(contextClass)));
    }

    /**
     * Walks the heap and keeps every place that holds a wanted value, in place of what an earlier scan kept.
     *
     * @param query what to look for, and where
     * @return the first matches
     */
    public ScanPage scanFirst(ScanQuery query) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SCAN_FIRST, query::write, ScanPage::read);
    }

    /**
     * Reads the kept places again and drops those that do not compare as asked.
     *
     * @param comparator one of the protocol's CMP_ constants
     * @param value the value to compare with as typed, or the lower bound
     * @param upperValue the upper bound as typed, for a range
     * @param pageSize the most places to return
     * @return the first places left
     */
    public ScanPage scanNext(int comparator, String value, String upperValue, int pageSize) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SCAN_NEXT, to -> to.i32(comparator).string(value).string(upperValue).i32(pageSize), ScanPage::read);
    }

    /**
     * Reads the current values of the kept places.
     *
     * @param pinnedOnly whether to read the pinned ones instead
     * @param pageSize the most places to return
     * @return the first places
     */
    public ScanPage scanRead(boolean pinnedOnly, int pageSize) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SCAN_READ, to -> to.bool(pinnedOnly).i32(pageSize), ScanPage::read);
    }

    /**
     * Writes a value into a kept place.
     *
     * @param id the place's id
     * @param value the new value as typed
     * @return the value it has now
     */
    public String scanWrite(long id, String value) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SCAN_WRITE, to -> to.i64(id).string(value), WireReader::string);
    }

    /**
     * Pins a kept place and writes a value into it over and over.
     *
     * @param id the place's id
     * @param value the value to hold as typed
     */
    public void scanFreeze(long id, String value) throws IOException
    {
        tell(LiveProtocol.MSG_SCAN_FREEZE, to -> to.i64(id).bool(true).string(value));
    }

    /**
     * Lets a frozen place change again.
     *
     * @param id the place's id
     */
    public void scanUnfreeze(long id) throws IOException
    {
        tell(LiveProtocol.MSG_SCAN_FREEZE, to -> to.i64(id).bool(false));
    }

    /**
     * Pins a place, which later scans then do not drop, or unpins it.
     *
     * @param id the place's id
     * @param on whether to pin it
     */
    public void scanPin(long id, boolean on) throws IOException
    {
        tell(LiveProtocol.MSG_SCAN_PIN, to -> to.i64(id).bool(on));
    }

    /** Forgets every kept, pinned and frozen place. */
    public void scanClear() throws IOException
    {
        tell(LiveProtocol.MSG_SCAN_CLEAR, nothing());
    }

    /**
     * Looks for the instances of a class by walking the heap, or among the objects the debugger parked.
     *
     * @param internalName the class's internal name
     * @param withSubclasses whether instances of subclasses count
     * @param maxInstances the most instances to return
     * @param maxVisited the most objects to look at
     * @param fromDropbox whether to take the parked objects
     * @return the instances
     */
    public InstancePage listInstances(String internalName, boolean withSubclasses, int maxInstances, int maxVisited, boolean fromDropbox) throws IOException
    {
        return connection.request(LiveProtocol.MSG_LIST_INSTANCES, to -> to.string(internalName).bool(withSubclasses).i32(maxInstances).i32(maxVisited).bool(fromDropbox), InstancePage::read);
    }

    /**
     * Reads the fields of an object, or some elements of an array.
     *
     * @param handleId the object's handle
     * @param firstElement the first element of an array
     * @param maxElements the most elements of an array
     * @return the fields or elements
     */
    public FieldPage instanceFields(long handleId, int firstElement, int maxElements) throws IOException
    {
        return connection.request(LiveProtocol.MSG_INSTANCE_FIELDS, to -> to.i64(handleId).i32(firstElement).i32(maxElements), FieldPage::read);
    }

    /**
     * Sets a field of an object or an element of an array.
     *
     * @param handleId the object's handle
     * @param declaringClass the binary name of the class that declares the field, or empty for an array element
     * @param field the field's name, or the element's index in brackets
     * @param typeDesc the field's descriptor
     * @param value the new value as typed
     * @return the value it has now
     */
    public String setInstanceField(long handleId, String declaringClass, String field, String typeDesc, String value) throws IOException
    {
        return connection.request(LiveProtocol.MSG_SET_INSTANCE_FIELD, to -> to.i64(handleId).string(declaringClass).string(field).string(typeDesc).string(value), WireReader::string);
    }

    /**
     * Tells whether the target can still be asked.
     *
     * @return false once the session was closed or the target has ended
     */
    public boolean isOpen()
    {
        return connection.isOpen();
    }

    /** Ends the session, upon which the agent undoes what it did for it. */
    @Override
    public void close()
    {
        connection.close();
    }
}
