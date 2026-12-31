# Debugger

JStudio debugs programs that have no source: it steps through the decompiled source or the bytecode, and shows the local
variables even if the class file does not name them. The same window serves two kinds of program.

- **A method in JStudio's own VM.** Right-click a method, choose **Debug Method...** (F11), enter the arguments and press
  **Debug**. It stops in front of the first instruction. Nothing outside JStudio is touched.
- **A program in another JVM.** Press **Run** on a class with a main method; the debugger is connected before the program
  runs its first instruction. **Debug -> Connect Debugger...** connects to a JVM that was started with
  `-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=127.0.0.1:5005`. A JVM that was started without such an
  option cannot be debugged later.

## Breakpoints

Click the left margin of the Source or Bytecode view, or use the context menu of a line. A breakpoint belongs to an
instruction, so it shows in both views. Breakpoints can be turned off one by one or ignored all at once, are saved with
the project, and follow renames and edits. They can be set while a program runs, and for classes it has not loaded yet.

A breakpoint only stops a program that runs the method as the project has it. If the method was edited and not patched, or the
program was built from another version, the breakpoint is left out and the console says so.

**Run to Here** in the context menu goes on to that line, once.

## Stepping

| Command | Key while paused | In the Source view | In the Bytecode view |
|---|---|---|---|
| Step Into | F7 | To the next line, or into a method of the project that is called on the way | One instruction, or into a call |
| Step Over | F8 | To the next line | One instruction, calls run through |
| Step Out | Shift+F8 | Until the method returns | Until the method returns |
| Resume | F9 | To the next breakpoint | To the next breakpoint |

**Step Instruction** always goes one instruction further. **Pause** stops a running program where it is. **Stop** ends a
method in JStudio's VM; **Disconnect** lets a program in another JVM go on without the debugger.

## The Debugger tab

- The call stack, with a choice of thread if the program has several. Selecting a call shows its code and variables.
- The variables. Objects and arrays open to show their fields and elements; values that changed since the last stop are
  coloured. Double-click a value or press F2 to change it. The Source view also shows the values beside the code.
- The operand stack, for methods in JStudio's VM. Other JVMs do not reveal it.
- The bytecode of the selected call, the list of breakpoints, and the output of a method in JStudio's VM.
- **Record** notes every instruction from then on, which makes the program slow. **Export Trace...** writes the notes to a
  text file.

## Changing code while it is debugged

**Recompile & Patch** changes the running program. Calls that were under way finish with the old code. The call stack marks
them as *replaced code*; they step by instruction, since the source shows the new code.

## Several threads

**Debug -> Suspend All Threads on Breakpoint** decides whether a breakpoint stops the whole program or only the thread that
reached it.
