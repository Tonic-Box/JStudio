# JStudio Features

A reference of the features available in JStudio, a Java reverse-engineering and static/dynamic
analysis IDE built on the [YABR](https://github.com/Tonic-Box/YABR) bytecode library.

## Projects & Files

- **Open** - load a `.jar`, a single `.class`, or a directory of classes; drag-and-drop onto the window (append or replace).
- **File explorer** - every open and save dialog has pinned and recent folders, back/forward/up, a breadcrumb path that can be typed over (Ctrl+L), and a sortable list; right-click a folder to pin it.
- **Projects** - save/load a `.jstudio` project database holding annotations (bookmarks, comments, renames, library jars) keyed to the target's SHA-256.
- **Libraries** - File > Libraries names the jars and directories that classes missing from the project are looked up in. They are used for renames, frames and the VM, and are never shown or exported.
- **Local History** - every change to the bytecode is a step that can be compared with the project as it is now and restored; named checkpoints are kept for good.
- **Recent files** - quick re-open list with a clear option.
- **Export** - single class, all classes to a directory, the source of every class to a folder or a zip, or repackage everything back into a JAR.
- **Mappings** - import the names a ProGuard, Tiny v2 or SRG file has for classes, methods and fields, and export what was renamed in the project to one. Names that cannot be given are left out and listed.
- **New class** - synthesize a class/interface/enum/annotation from scratch.
- **Resources** - browse, import, view, and delete non-class files bundled in the artifact.

## Editor & View Modes

A tabbed editor renders each class through multiple views (selectable from the view dropdown):

- **Source** - decompiled Java with syntax highlighting; editable with recompile-back-to-class.
- **Bytecode** - JVM disassembly with color-coded opcodes, offsets, and resolved operands.
- **Dual** - bytecode and source side-by-side, linked by double-click (click a line on either side to highlight the corresponding line(s) on the other).
- **SSA IR** - Static Single Assignment intermediate representation.
- **AST IR** - abstract syntax tree of the decompiled source.
- **LLVM IR** - LLVM lowering of the SSA form.
- **Control Flow (CFG)** - basic-block graph with bytecode/IR toggle and per-block detail.
- **Program / System / Code Property graphs (PDG/SDG/CPG)** - dependence and property graph views.
- **Call Graph** - method call hierarchy with depth control and invoke-type-colored edges.
- **Const Pool** - constant-pool entry browser with filtering.
- **Attributes** - class/field/method attribute tree.
- **Statistics** - class metrics dashboard (method sizes, complexity, opcode distribution).
- **Hex** - raw class-file bytes.

### Source view specifics

- **Recompile** - edit decompiled source; a floating toolbar shows error/warning counts and recompiles changes back into the class.
- **Go to Definition** - Ctrl+Click a type/method/field to jump to its declaration, found through the bytecode the source was written from.
- **Usage Lenses** - clickable "N usages" counts above each class, method, and field declaration that open Find Usages; toggle via View ▸ Usage Counts.
- **Hide Annotations** - toggle annotation display in decompiled output.
- **Comments & Bookmarks** - shown as gutter icons inline.
- **Find** - in-view search panel with match case, whole word and regular expressions.

## Navigation

- **Navigator tree** - package/class hierarchy with live search filtering and a separate resources root.
- **Context actions** - Find Usages, Rename (class/method/field with every reference; a method together with those it overrides and those overriding it), Execute Method, Fuzz & Generate Tests, copy name/descriptor/reference, add class, import resource.
- **Find Usages** - bidirectional cross-references; results navigate to the exact source line and select the referenced name. Class searches resolve to type references; field/method searches to their access sites - including references inside inlined lambda bodies.
- **Type hierarchy** - what a class extends and implements and what extends and implements it, as a tree (Ctrl+H).
- **Implementations and super methods** - from a method to those that override or implement it (Ctrl+Alt+B) or to the one it overrides (Ctrl+U), also for classes.
- **History** - back/forward navigation; numbered bookmarks (Alt+0 to Alt+9); breadcrumb bar per tab; go-to-class and go-to-line.
- **Inspector** - properties panel showing class/method/field metadata and complexity metrics.

## Query & Search

- **Query Explorer** - a composable query DSL for code searches with syntax highlighting and a hierarchical results table (see [query-dsl.md](query-dsl.md)).
- **Search** - text/regex search across classes, methods, and fields.
- **Strings** - extract and search constant-pool strings with frequency and pattern matching.
- **Similarity** - detect duplicate and renamed methods.

## Static Analysis

- **Code Analysis (simulation)** - abstract interpretation that finds opaque predicates, dead code, recovered (decrypted) strings, taint flows, and method purity; results table with filtering and JSON/HTML export.
- **Cross-reference database** - every class/method/field reference, used by Find Usages and the usage lenses.
- **Complexity metrics** - cyclomatic complexity, block/branch/loop counts.

## Debugger

Debugs methods in JStudio's own VM and programs in another JVM in the same window. See [Debugger](debugger.md).

- **Run** - start a class with a `main` method in a JVM of its own, with arguments, VM options, working directory and JDK to choose, its output and an input line. The debugger and the live tools are connected to it.
- **Breakpoints** - on a source line or an instruction, set from either view; can be turned off or ignored, are saved with the project, and follow renames and edits.
- **Stepping** - into, over and out by source line or by instruction, run to a line, pause; every instruction of a JVM can be stepped, not only lines.
- **Variables** - locals, fields and array elements, shown and edited, with the names of the decompiled source even if the class records none; the operand stack in JStudio's VM.
- **Threads** - choose which thread to look at and to step, and whether a breakpoint stops all of them.
- **Recording** - note every instruction that runs and export the record as text.

## Dynamic Analysis (interpreting VM)

- **VM Console** - interactive shell to execute methods, inspect variables, and create objects.
- **Execute Method** - run a method with typed or built arguments, an instruction limit and a Stop button, and inspect the return value, exception, call trace, and output. Every run starts from fresh classes.
- **Heap Forensics** - run a method and see every object it allocates: counts per class, fields and elements, where each was allocated, what was written to it and when, and the change between two runs.
- **VM lifecycle** - initialize, reset, and inspect VM status.

## Live Debugging (attach to a running JVM)

Connect to a running program (Java 11 or later) on the same machine, or start one with Run. See [Live Debugging](live-debugging.md).

- **Attach & browse** - load the target's classes into the project and decompile them via YABR.
- **Patch & Continue** - recompile the open class and live-redefine it; a source edit grafts only the changed method bodies onto the running class, so untouched methods and synthetic members are preserved.
- **Live objects** - list the objects of a class, follow their references, and edit fields and array elements.
- **Live statics** - view and inline-edit a class's static fields, and invoke its static methods, with a Stop button.
- **Value scanner** - find fields by value, narrow the matches scan by scan, and edit, watch or freeze them.
- **Live profiler** - per-second live graphs of CPU, heap, metaspace, GC, threads, and loaded classes.
- **Flight recorder** - record CPU, allocations, locks and exceptions and analyze them with flame graphs that lead to the source.
- **Method tracing** - list the calls of chosen methods, of all methods of a class or of everything that implements an abstract method, with arguments, result, exception and time; what is called too often is counted instead of shown.
- **Live threads & deadlocks** - list threads with their stacks and find threads that wait for one another.
- **Scratch pad** - compile Java and run it inside the program.
- **Class capture** - add classes to the project as the program loads them, including ones made at run time.
- **Renaming** - rename while connected; JStudio translates between the names of the project and the program.

## Deobfuscation

- **Encrypted string detection** - heuristic scan (Base64/hex/entropy/non-printable) of constant-pool strings.
- **Decryptor identification** - locate likely decryption methods by signature and naming.
- **Auto-decrypt** - run a detected decryptor on the arguments at its call sites (single or batch), then replace the calls by the plaintext.
- **Name recovery** - batch-deobfuscate class/method/field names.

## Transforms

- **SSA optimizations** - constant folding, copy propagation, dead-code elimination, strength reduction.
- **Remove dead members** - find the classes, methods and fields nothing reaches from the entry points, check them in a tree, and remove them. Keep and skip lists leave out what is used in ways the code does not show.
- **Script Editor** - scripts in a JavaScript-like language or Groovy that search the project or change its code, for a method, a class or everything, with a console, a Stop button and a reference.
- **Recompute stack frames** - rebuild stack map frames; classes that cannot be done are left as they were and named with the reason.

## Test Generation

- **Fuzz testing** of a method with generated or fixed arguments, and **JUnit 4/5 export** of the observed results and exceptions.

## Extensibility

- **Script helpers** - the project, call graph, data flow, source and instructions, annotations, patterns, types, simulation and results, the same in both languages.
- **Plugin API** - plugins that add to the window, and analyzer and transformer plugins for the command line, over the same project, analysis, and YABR access.
- **[Command line](cli.md)** - `info`, `decompile`, `query`, `run`, `repl` and `batch` subcommands for target inspection, decompiling, searching and plugin/script execution (`--cli`), with exit codes and clean JSON or CSV output for use in scripts.

## UI & Configuration

- **Command palette** - every command by name with Ctrl+Shift+P; one that cannot run says why.
- **Panels** - navigator, inspector, query explorer, console, debugger, bookmarks, comments, local history and search results, docked anywhere or in windows of their own.
- **Console** - multi-level logging output.
- **Bookmarks & Comments** - persistent annotations on classes/members, listed in dedicated panels and shown in the gutter.
- **Themes** - 8 built-in themes with live switching.
- **Preferences** - editor font, theme, word wrap, and update-check behavior; window/layout state persisted.
- **Self-update** - checks GitHub releases and can download, verify (SHA-256), and swap in a new build.
- **Status bar** - progress, current position/view, and transient messages.
