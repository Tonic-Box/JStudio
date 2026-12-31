# JStudio Live internals

Design notes for `live-agent`, `live-client`, `live-debug`, `com.tonic.service.live` and `com.tonic.service.recording`.
The user-facing guide is `live-debugging.md`; this file records the reasons behind the implementation, which the code
does not carry.

## Connecting

- JStudio listens on a free local port and the agent connects back to it, so nothing in the target ever listens and a
  target that is slow to start is simply waited for.
- Both sides hold a random token. The agent shows its half first and JStudio answers with the other half, so neither a
  foreign program that finds the port nor a foreign listener gets further than the greeting. The token goes to the
  agent as an argument when it is loaded into a running JVM, and in the environment variable `JSTUDIO_LIVE_TOKEN` when
  the program is started by JStudio, because other users can read a command line.
- `LiveProtocol.VERSION` is part of the greeting. A target that still has the agent of another JStudio version in it is
  refused with a message instead of being misread.
- Everything the agent does belongs to its connection and ends with it: frozen values, class capture, traced methods, a
  recording, code that was sent, the caught output. Attaching again to the same JVM starts from nothing.

## Wire protocol

- A message is a length, a type, the number of the request it belongs to and a body. Each body is written and read by
  the class it is named after (`WireWriter`, `WireReader`), so the two sides cannot drift apart. Strings have a 32-bit
  length; a class name uses the internal form (`com/foo/Bar`).
- Replies are matched by number, so requests of several threads may overlap, and one that is given up after five minutes
  does not disturb the others. Ordinary requests are carried out one after the other by the agent; code that was sent
  runs beside them on its own thread and can be interrupted with `MSG_CANCEL`.
- Class files are fetched in batches with a limit on the size of a reply. Reading them one by one made attaching to a
  large program take minutes.
- Events are delivered on a thread of their own, so a slow listener cannot hold up replies.

## Agent

- It opens the packages of the platform modules to itself at the start. Without that, reading fields fails on Java 17
  and later and values held in JDK containers are never found.
- Its own classes and the ones the JVM hides (`/0x...` in the name, which cannot be asked for by name) are not listed.
  Neither are the accessor classes that Java makes to call members by reflection.
- Only the bytes the JVM hands to a transformer are the current ones, so reading a class asks the JVM to transform it
  again. The JVM refuses a whole batch for one class it cannot transform, so a refused batch is split.
- A class whose static initializer has not run is shown without values: reading them would run it early.
- Bytecode is read with a transformation that is made to fail once the transformer has seen the class (`ClassFetch`). One
  that succeeds would install the class again even without a change: breakpoints and compiled code are lost, and a later
  patch of a method that runs since before then makes Java 11 mix up old and new bytecode and crash.
- Code that is sent goes into a throwaway class loader on top of the context class's loader, so it sees what that class
  sees, can be sent again under the same name, and does not pile up. Its output is caught per thread; what the program
  itself prints goes where it always went.
- Stack traces of such code are shown without the agent's and the reflection frames beneath it.
- The heap walk starts at the static fields of the program's classes, the threads and the windows, nearest objects
  first, and stops after a few seconds or a number of objects. The reply says when it stopped early. It holds nothing
  afterwards: objects and scan results are known by number through weak references.
- Strings and boxed numbers are matched by the type of the value, so a string in an `Object` field or in a collection's
  array is found. A match of the kind "number" is kept under its real type.
- A scan keeps two sets, the matches that further scans narrow and the pinned places, which survive narrowing. Frozen
  values are written again every 80 ms.

## Names

- A JVM keeps the names it started with, whatever is renamed in the project later. `LiveNames` holds the state of the
  project at the time of attaching and translates in both directions: classes to patch, classes that are loaded later,
  stack frames, labels of objects, recordings. Screens show the project's names only.
- A class that is translated brings its supertypes along, since a member it inherits is renamed with the class that
  declares it.
- The JVM drops the source file name of frames that were running when their class was read. Such a frame is shown with its
  line alone.

## Patching

- Only method bodies can be replaced in a running JVM. A source edit therefore grafts the changed methods onto the
  running class, which keeps its exact set of members; methods are compared by their printed syntax tree, so formatting
  is not a change. The bytecode editor sends the whole class, whose members already match.
- Snippets are compiled for the class file version of the target's classes, which the target can always run, even when it
  is older than the JDK that runs JStudio. Classes used by a unique simple name are imported.
- The index of JDK classes for snippets covers `java.base` and some everyday packages, which avoids clashes such as
  `java.awt.List`.

## Method tracing

- `service.live.trace` weaves calls of a hook class into the chosen methods with YABR's instrumentation, and the agent
  installs the result by transforming the class again. The JVM keeps the original, so a class gets it back by being
  transformed once more without the agent, and reading the class still gives the code of the project.
- Code of any class loader has to find the hook, which is therefore a class in `java.lang`. It holds nothing but method
  handles that the agent binds to its recorder. They do nothing when no one traces, so code that is still running when
  tracing ends does no harm. The class cannot be unloaded; it stays without effect.
- The recorder runs on the threads of the program. It takes no lock, calls no code of the program (no `toString`, no
  `getMessage`) and catches everything. Another thread of the agent sends what was noted ten times a second, and a
  shutdown hook sends the rest when the program ends.
- The limit is one per method. With one for all, a single method that is called all the time would use it up and hide
  the calls worth seeing.
- A constructor that fails before it has called the constructor of its superclass is reported without its end, since the
  JVM does not let that code be guarded.
- Added code moves the instructions. `TracedCode` has the offsets of both versions, and the debugger uses it to set
  breakpoints and to show a stopped method as it is in the project. A step that ends in added code goes on.
- Patching a class replaces its traced code, so `LiveProject.redefine` traces the methods again afterwards.

## Recordings

- Allocations come from the events for new thread-local buffers and for objects outside them. Their sizes add up to
  what was allocated (within about 1 % of a known 1 GB on Java 11, 17 and 21), while the sampling event that Java 16 records by
  default showed less than a tenth of it and is turned off.
- An error is recorded by the JVM once as an error and again for its constructors as an exception. Each is counted
  once.
- Waiting for a lock is listed under Locks. Waiting for something to happen, such as an idle worker waiting for work, is
  listed under Waits, as it says nothing about contention.
- Threads that sit in native code are mostly blocked there, so these samples do not count as CPU.
- A recording is a file in the target's temporary folder, which JStudio can read because attaching is local. It is
  deleted with JStudio.

## Debugger

`service.debug` has one `DebugSession` for every debugged program. What differs between programs is behind
`DebugTarget`: `VmTarget` for JStudio's VM, `JvmTarget` for another JVM, which uses `JvmDebugger` of `live-debug` over JDI.

- A place in a program is a method and a bytecode offset (`CodePlace`). Source lines are only looked up for display and
  for stepping, so the views, the breakpoints and both kinds of program share one kind of address.
- A session has two threads. The mover runs the program and reads it while it stands; the controls thread pauses it and
  sets breakpoints meanwhile. A move waits for the breakpoints that were set before it.
- The decompiler ties a source line to the last instruction of its statement. `StatementLines` finds the instructions
  that lead up to it, so a breakpoint stops before a statement and a step ends in front of the next one.
- Classes without debug information name no variables, and JDI then shows none. The JVM reads any slot nevertheless if
  it is told the type. `LocalSlots` gets the types from the frames computed for the code and the names from the
  decompiler; `SlotVariables` builds the variable JDI does not offer. This needs `--add-opens jdk.jdi/com.sun.tools.jdi`,
  which the jar's manifest carries as `Add-Opens`.
- JDI cannot read the operand stack of a frame.
- Run opens a port and starts the program with `server=n,suspend=y`, so the JVM connects to JStudio and has run nothing
  when breakpoints are set. No port has to be guessed.
- The offset of a breakpoint only means something in the code it was set in, and one in the middle of an instruction can
  crash the JVM. `ProjectCode` therefore compares the code that runs with the project's before one is set.
- A JVM forgets the breakpoints of a class whose code is replaced, and JDI does not notice when the agent replaces it.
  `LiveCodeReplacedEvent` makes the debugger drop what JDI remembers of the classes and set the breakpoints again.
- A call that was under way when its method was replaced runs on in the old code, for which the JVM no longer has a name.
  `JvmDebugger` remembers what ran at which height of the stack, and `ProjectCode` keeps the old method. Lines are not
  shown for such a call, because the source belongs to the new code.
- While the program is stopped the agent's own threads go on, so the live tools can read a heap that stands still. The
  agent runs no code of the program and takes none of its locks.
- `ObjectParking` lets the agent have objects that only the debugger can find: the JVM is stopped, the instances of a
  class are put into a static field of the agent, and the agent takes them from there. Where JDI cannot list instances
  the agent walks the heap itself.

## Deadlocks

- A blocked thread waits for one lock at a time, so every thread in the graph of who waits for whom has at most one
  successor, and every deadlock is a ring that is found by following them.

## Packaging

- The agent is plain `java.lang.instrument` for Java 11 and later and has no dependencies. The root build stages it as
  `agent/live-agent.bin` in JStudio's jar, from where it is copied to a temporary folder under a name that contains its
  checksum.
- `DropBox`, where the debugger puts objects for the agent, is found by the debugger by name on the agent's loader.
