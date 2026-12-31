# JStudio Live - attach to a running JVM

JStudio Live connects to a running program (Java 11 or later) on the same machine. It loads the program's classes into a
project, replaces method bodies while the program runs, shows and changes its data, and records what it does.

## Connecting

- **Attach -> Attach to Live JVM...** lists the running JVMs. Attaching replaces the current project by the classes the
  JVM has loaded; "Include JDK classes" adds those of Java itself.
- **Run** on a class with a main method starts the program from the project, connected from the start. The project stays
  open. The [debugger](debugger.md) is connected as well.
- **Attach -> Detach** ends the connection. The program goes on with the changes that were made, and the project keeps
  the classes.

Classes, methods and fields can be renamed while connected. The program keeps its own names, and JStudio translates
between the two everywhere.

## The Attach menu

| Item | What it does |
|---|---|
| Toggle Method Trace | Lists the calls of the method at the caret, or stops to; see [Tracing methods](#tracing-methods) |
| Traced Calls | Opens the list of those calls |
| Stop Tracing | Gives every traced method its own code back |
| Find Deadlocks | Shows threads that wait for one another in a ring, and how many wait for a lock at all |
| Patch Live Class | Makes the class of the front tab run as it is in the project, for example after an edit in the bytecode editor |
| Java Scratch Pad... | Compiles Java statements and runs them inside the program |
| Add Loaded Classes | Adds classes the program has loaded and the project does not have |
| Capture Loading Classes | Adds classes as the program loads them, including ones made at run time; on from the start |

**Debug -> Connect Debugger...** connects the debugger to a JVM that was started with a debugger port, as host:port. A running
JVM cannot be made to accept a debugger later. Start it with
`-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005` for that, or use Run.

## Changing code

Edit the source of a class and press **Recompile & Patch**. Only the methods that changed are replaced; all others keep
their exact bytecode. The JVM takes new method bodies only: adding or removing members or changing the hierarchy is
refused with a message. A method that is running goes on with its old body until it is called again.

## Tracing methods

Right-click a method in the tree and choose **Trace Method**, a class for **Trace All Methods**, or an abstract method for
**Trace Implementations**. In the Source view it is **Toggle Method Trace**. The **Traced Calls** tab then lists the calls as
they happen: when and on which thread, with which arguments, what the method returned or threw, and how long it took. Calls
that were made by another traced call are indented.

- Select a call to read its values in full, and double-click it to open the method.
- **Filter** keeps the calls whose method, thread or values contain a text. **Hold** stops the list from moving; calls are
  still recorded.
- **Calls per second and method** limits what is reported, so that a method that is called all the time neither slows the
  program much nor hides the others. Calls beyond the limit are counted. The last 20,000 calls are kept.
- Stop a single method in the context menu of the tree or of one of its calls, or all of them with **Stop Tracing**.

A traced method runs with a little more code, which is taken out again when tracing stops or JStudio detaches. Breakpoints
keep working in it. The times include that code, so those of very short methods say little. Classes of Java itself and
native methods cannot be traced.

## The Live views of a class

The view selector of an open class has a **Live** section while connected.

- **Statics** shows the static fields and edits those that hold primitives, strings and boxed numbers. Static methods can
  be invoked with arguments; the result, what was printed and the stack trace of a failure are shown, and **Stop**
  interrupts them. A class that the program has not initialized yet is shown without values.
- **Instances** lists objects of the class, with those of subclasses if wanted. Select one to see and edit its fields,
  double-click a reference to follow it, and go back with **Back**. Large arrays are shown in pages. Objects are found by
  walking the heap from the program's static fields, threads and windows for a few seconds; the list says when that was
  not enough to see everything. With the debugger connected the JVM names all objects instead.

## The tools on the right

- **Threads** lists the threads with their stacks. Double-click a frame to open the method.
- **Profiler** draws CPU, heap, metaspace, garbage collection, threads and loaded classes once a second.
- **Value Scanner** finds fields and array elements by value, narrows the matches with further scans (changed, increased,
  between and so on), and edits, watches or freezes them.
- **Recorder** makes Flight Recorder recordings, if the JVM has it. Choose what to record, press **Start**, and **Stop** or
  **Snapshot**. Double-click a recording to analyze it, or save it for JDK Mission Control. Recordings stay in the list
  after detaching.

The analysis has these tabs, each only if there is something to show. A double-click on a method opens it.

| Tab | Shows |
|---|---|
| Overview | Length, number of events, events by type |
| CPU | Flame graph and methods by samples, on their own and with what they called |
| Allocations | Bytes allocated, by place and by class |
| Locks | Time spent waiting for a lock that another thread held |
| Waits | Time spent waiting for something to happen, such as an idle worker for work |
| Exceptions | Exceptions and errors that were created, by class |

## Scratch pad

Write Java statements; `import` lines may come first, and a final `return <expression>;` gives the result. **Run**
(Ctrl+Enter) compiles them against the project's classes and runs them inside the program with the class loader of the
context class. Classes are completed and imported by simple name. Messages of the compiler name the line in the pad.
**Stop** interrupts the code. Each run starts fresh, and only public members of classes in other packages can be used. The
first run asks for confirmation, as such code can do anything the program can.

## Scripts and plugins

Scripts have the `live` object (`live.threads()`, `live.deadlocks()`, `live.captureLoads(on)`,
`live.redefineFromProject("com/foo/Bar")`), plugins have `LiveApi`. Both use the project's names.

## Limits

- Classes the JVM hides, such as those of lambdas, cannot be read and are left out.
- The live tools need Java 11 or later in the target. A program that is run with an older Java only has the debugger.
- Code that ignores interruption cannot be stopped.
