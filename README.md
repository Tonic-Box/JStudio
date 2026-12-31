![img.png](img.png)
![img_1.png](img_1.png)

A Java reverse engineering and static analysis IDE for analyzing, decompiling, and transforming Java bytecode.

Powered by [YABR](https://github.com/Tonic-Box/YABR)

## Features

### Multi-View Editor

**Code Views**
- **Source** - Decompiled Java with syntax highlighting
- **Bytecode** - JVM instructions with color-coded opcodes
- **Dual** - Source and bytecode side-by-side, linked by double-click

**IR Views**
- **SSA IR** - Static Single Assignment intermediate representation
- **AST IR** - Abstract Syntax Tree representation
- **LLVM IR** - LLVM lowering of the SSA form

**Graph Views**
- **Control Flow** - Basic block CFG with bytecode/IR toggle
- **Program Dependence** - Data and control dependency graph
- **System Dependence** - Interprocedural dependence graph
- **Code Property** - Unified code property graph
- **Call Graph** - Method call hierarchy with depth control and invoke-type colored edges (virtual, static, special, interface, dynamic)

**Other Views**
- **Const Pool** - Constant pool entry browser with filtering
- **Attributes** - Class, field, and method attributes tree view
- **Statistics** - Class metrics dashboard with charts (method sizes, complexity, opcode distribution)
- **Hex** - Raw class file bytes

### Run

- **Run main()** - Classes with a `public static void main(String[])` show a green play badge (navigator + editor gutter); Run launches the app from that entry point in a separate JVM (so its `System.exit`/crash can't affect JStudio), with program args / VM options / working dir, its output and an input line, Terminate, and exit code. Static-analysis mode only (hidden while attached to a live JVM). Runs the current edited state; standalone classpath (no external deps), JStudio's own JDK. **Connects the debugger and the live tools** to the launched process (breakpoints, Threads/Profiler/Recorder, scratch pad, patch-live) - removed when it exits or you detach (detach leaves it running).

### Analysis Tools

- **Call Graph** - Method call hierarchy visualization
- **Pattern Search** - Find method calls, field access, allocations, type casts
- **Similarity** - Detect duplicate and renamed methods
- **Code Analysis** - Find opaque predicates, dead code, decryption patterns
- **Strings** - Extract and search constant pool strings
- **Query Explorer** - Composable query language for code searches — see the [Query DSL reference](docs/query-dsl.md)
- **Cross-References** - Bidirectional symbol reference tracking
- **Type Hierarchy** - What a class extends and implements and what extends and implements it; go to implementations, overriding and overridden methods
- **Usage Lenses** - Clickable "N usages" counts on class, method, and field declarations in the source view that open Find Usages (toggle: View ▸ Usage Counts)
- **AI Chat** - A right-dock assistant that answers questions about the loaded project

### Debugger

- **One debugger for two kinds of program** - Methods in JStudio's own VM and programs in another JVM (started with Run, or connected by host and port)
- **Breakpoints** - On a source line or an instruction; saved with the project, following renames and edits
- **Stepping** - Into, over and out by source line or by instruction, run to a line, pause
- **Variables** - View and edit locals, fields and array elements, also in classes without debug information
- **Call stack and threads** - Look at every call and thread that stands still
- **Tracing** - Record every instruction that runs and export the record

See the [Debugger guide](docs/debugger.md).

### Live Debugging (attach to a running JVM)

- **Attach** - Attach to a running JVM (Java 11 or later) and browse its loaded classes via YABR
- **Patch & Continue** - Recompile a class and live-redefine it, grafting only the changed method bodies onto the running class
- **Live objects & statics** - List the objects of a class and edit their fields; view and edit static fields and invoke static methods
- **Method tracing** - List the calls of chosen methods with their arguments, results, exceptions and times while the program runs
- **Value scanner** - Find fields by value, narrow the matches, and edit, watch or freeze them
- **Live profiler** - Per-second live graphs of CPU, heap, metaspace, GC, threads, and loaded classes
- **JFR recorder** - Capture Flight Recorder recordings of CPU, allocations, locks and exceptions, then analyze them in-app with flame graphs that lead to the source, or export the `.jfr`
- **Threads & Deadlocks** - List threads and detect deadlock cycles from the live wait-for graph
- **Java scratch pad** - Write Java, compile it against the target's classes, and run it inside the attached JVM (stdout/result/exceptions returned)
- **Class capture** - Add classes to the project as the program loads them, including ones made at run time
- **Renaming** - Rename while connected; the program keeps its names and JStudio translates

See the [Live Debugging reference](docs/live-debugging.md).

### Heap Analysis

- **Object Browser** - Explore allocated objects by class
- **Field Inspection** - View object fields and arrays
- **Snapshots** - Capture and compare heap state
- **Forensics** - Track object creation and mutations

### Test Generation

- **Method Execution** - Run methods with custom arguments
- **Fuzz Testing** - Automated input generation
- **JUnit Export** - Generate JUnit 4/5 test cases

### Deobfuscation

- **String Detection** - Find encrypted strings
- **Decryptor ID** - Locate decryption methods
- **Auto-Decrypt** - Execute decryptors to reveal strings
- **Name Recovery** - Deobfuscate class/method/field names

### Export and Mappings

- **Sources** - Write the source of every class to a folder or a zip
- **Mappings** - Import names from ProGuard, Tiny v2 and SRG files, and export the renames of a project to them

### Code Transformation

- **Script Editor** - Scripts in a JavaScript-like language or Groovy that search the project or change its code
- **Optimizations** - Constant folding, copy propagation, dead code elimination, strength reduction
- **Remove Dead Members** - Whole-project reachability analysis removes unused methods, fields, and classes; inheritance-aware (keeps overrides of JDK/library types) with a preview tree, keep/skip lists, and write-only field removal
- **Stack Frames** - Recompute stack map frames

### UI

- Tabbed editor with multiple views per class
- Navigator tree with package hierarchy
- Inspector with the metadata of the selected class, method or field
- Every command in one searchable list (Ctrl+Shift+P)
- Panels that can be docked anywhere or moved to windows of their own
- Console with multi-level logging
- 8 built-in themes

## Building & Running
When running from IDE use the `-dev` flag to disable update checks
```bash
./gradlew run              # Run directly
./gradlew build            # Compile + test + create JAR
./gradlew shadowJar        # Create fat JAR only
```

```bash
java -jar build/libs/JStudio.jar           # Launch GUI
java -jar build/libs/JStudio.jar --cli     # Launch CLI
```

## Usage

1. **Open**: File -> Open (Ctrl+O) to load JAR, directory, or class file
2. **Navigate**: Browse packages and classes in the tree
3. **View**: Switch views using the dropdown or View menu
4. **Analyze**: Use the Analysis menu for graphs and searches, or the Query tab for [DSL queries](docs/query-dsl.md)
5. **Debug**: Right-click method -> Debug Method
6. **Execute**: Right-click method -> Execute Method
7. **Transform**: Use Transform menu for scripts and optimizations

## Keyboard Shortcuts

**File**

| Action | Shortcut |
|--------|----------|
| Open JAR/Class | Ctrl+O |
| Open Recent | Ctrl+Shift+O |
| Save Project | Ctrl+S |
| Save Project As | Ctrl+Shift+S |
| Export Class | Ctrl+Alt+E |
| Export as JAR | Ctrl+Shift+J |
| Close Tab | Ctrl+W |
| Close Project | Ctrl+Shift+W |
| Exit | Ctrl+Q |

**Navigation**

| Action | Shortcut |
|--------|----------|
| Find a Command | Ctrl+Shift+P |
| Go to Class | Ctrl+G |
| Go to Line | Ctrl+L |
| Type Hierarchy | Ctrl+H |
| Go to Implementation | Ctrl+Alt+B |
| Go to Super Method | Ctrl+U |
| Navigate Back | Alt+Left |
| Navigate Forward | Alt+Right |
| Go to Bookmark 0-9 | Alt+0 to Alt+9 |

**Edit**

| Action | Shortcut |
|--------|----------|
| Copy | Ctrl+C |
| Find in File | Ctrl+F |
| Find in Project | Ctrl+Shift+F |
| Add Bookmark | Ctrl+B |
| Add Comment | Ctrl+; |
| Preferences | Ctrl+, |

**Views**

| Action | Shortcut |
|--------|----------|
| Source View | F5 |
| Bytecode View | F6 |
| SSA IR View | F7 |
| Hex View | F8 |
| Call Graph View | Ctrl+Shift+G |
| Refresh | Ctrl+F5 |
| Word Wrap | Alt+Z |

**Panels**

| Action | Shortcut |
|--------|----------|
| Toggle Navigator | Ctrl+1 |
| Toggle Tool Windows | Ctrl+2 |
| Toggle Console | Ctrl+3 |
| Toggle Bookmarks | Ctrl+Shift+B |
| Rearrange Layout | Ctrl+Shift+L |

**Font**

| Action | Shortcut |
|--------|----------|
| Increase Font | Ctrl+= |
| Decrease Font | Ctrl+- |
| Reset Font | Ctrl+0 |

**Analysis**

| Action | Shortcut |
|--------|----------|
| Run Analysis | F9 |
| Code Analysis | F10 |

**Transform**

| Action | Shortcut |
|--------|----------|
| Apply Transforms | Ctrl+Shift+T |
| Script Editor | Ctrl+Alt+S |
| String Deobfuscation | Ctrl+Shift+D |

**VM and debugger**

| Action | Shortcut |
|--------|----------|
| Debug Method | F11 |
| VM Console | Ctrl+Shift+C |
| Execute Method | Ctrl+Shift+E |
| Heap Forensics | Ctrl+Shift+H |

**Debugger, while a program is paused**

| Action | Shortcut |
|--------|----------|
| Step Into | F7 |
| Step Over | F8 |
| Step Out | Shift+F8 |
| Resume | F9 |

**Help**

| Action | Shortcut |
|--------|----------|
| Keyboard Shortcuts | F1 |

## CLI Mode

```bash
java -jar JStudio.jar --cli --help
```

### Commands

```bash
# Display info
java -jar JStudio.jar --cli info app.jar
java -jar JStudio.jar --cli info app.jar --stats --json
java -jar JStudio.jar --cli info app.jar -c com.example.Main

# Decompile to a folder or zip, or print classes
java -jar JStudio.jar --cli decompile app.jar -o src.zip
java -jar JStudio.jar --cli decompile app.jar -c com.example.Main

# Search with the query language
java -jar JStudio.jar --cli query app.jar 'FIND methods WHERE HAS call WHERE (name == "exec")' -o matches.csv

# Run plugin/script
java -jar JStudio.jar --cli run app.jar -p script.groovy
java -jar JStudio.jar --cli run app.jar -p script.js
java -jar JStudio.jar --cli run app.jar -p plugin.jar -o results.json
java -jar JStudio.jar --cli run app.jar -p plugin.jar -P key=value --export out

# Interactive REPL
java -jar JStudio.jar --cli repl app.jar

# Batch processing
java -jar JStudio.jar --cli batch *.jar -p analyzer.groovy --parallel
```

The exit code is 0 for success, 1 when the plugin or script failed and 2 for input that cannot be used. The result goes
to standard output, everything else to standard error. `--help` after a command lists its options.

### REPL Commands

| Command | Description |
|---------|-------------|
| `:load <path>` | Load JAR/class/directory |
| `:classes [pattern]` | List classes |
| `:methods <class>` | List methods |
| `:info <class>` | Show class details |
| `:run <script>` | Execute script |
| `:quit` | Exit |

## Dependencies

- [FlatLaf](https://www.formdev.com/flatlaf/) - Swing look and feel
- [RSyntaxTextArea](https://github.com/bobbylight/RSyntaxTextArea) - Syntax highlighting
- [JGraphX](https://github.com/jgraph/jgraphx) - Graph visualization
- [JavaParser](https://javaparser.org/) - Java parsing
- [YABR](https://github.com/Tonic-Box/YABR) - Bytecode analysis
- [picocli](https://picocli.info/) - CLI framework
- [JLine](https://github.com/jline/jline3) - Terminal handling
- [Groovy](https://groovy-lang.org/) - Scripting support

## License

MIT
