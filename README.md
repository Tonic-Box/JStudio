# JStudio

![JStudio, a Java reverse engineering and bytecode analysis IDE](img.png)
![The control flow graph of a method in JStudio](img_1.png)

An IDE for reverse engineering Java: decompile, analyze, debug and change compiled programs, also while they run.
Powered by [YABR](https://github.com/Tonic-Box/YABR).

## Download

Get `JStudio.jar` from the [latest release](https://github.com/Tonic-Box/JStudio/releases/latest) and start it with
Java 11 or later:

```bash
java -jar JStudio.jar
```

Live debugging needs a full JDK, not only a JRE.

Open a jar, a class file or a folder with Ctrl+O, or drop it on the window. Ctrl+Shift+P finds every command by name
and F1 lists the keyboard shortcuts.

## Features

- **Decompile and edit** - read a class as Java or bytecode, or both side by side, and compile your changes back into it
- **Look deeper** - SSA, AST and LLVM forms, control flow, call and dependence graphs, constant pool and hex
- **Search** - usages, type hierarchies, strings, similar methods, and a [query language](docs/query-dsl.md) for the rest
- **Debug** - breakpoints, stepping and editable variables, in JStudio's own VM or a program in another JVM
- **Attach to a running JVM** - patch its classes, trace calls, edit objects, and profile it while it runs
- **Deobfuscate** - decrypt strings, recover names, and remove dead code
- **Test** - run a method with your own arguments, fuzz it, and export JUnit tests
- **Automate** - scripts in a JavaScript-like language or Groovy, plugins, and a [command line](docs/cli.md)

The [feature list](docs/FEATURES.md) has the details.

## Documentation

- [Features](docs/FEATURES.md)
- [Debugger](docs/debugger.md)
- [Live debugging](docs/live-debugging.md)
- [Query language](docs/query-dsl.md)
- [Command line](docs/cli.md)
- [Script reference](src/main/resources/com/tonic/script/reference/overview.md)
- [Sample plugin](sample-plugin/src/main/java/com/tonic/sample/SamplePlugin.java)

## Building

Needs JDK 11.

```bash
./gradlew run --args="-dev"   # start JStudio without the update check
./gradlew build               # run the tests and create build/libs/JStudio.jar
```

## Credits

Built with [FlatLaf](https://www.formdev.com/flatlaf/), [RSyntaxTextArea](https://github.com/bobbylight/RSyntaxTextArea),
[JGraphX](https://github.com/jgraph/jgraphx), [JavaParser](https://javaparser.org/), [picocli](https://picocli.info/),
[JLine](https://github.com/jline/jline3) and [Groovy](https://groovy-lang.org/).

## License

[MIT](LICENSE)
