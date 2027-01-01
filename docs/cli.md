# Command line

`--cli` runs JStudio without a window:

```bash
java -jar JStudio.jar --cli <command>
```

`--help` lists the commands, and after a command its options. A target is a jar, a class file or a folder of classes.

## Look at a target

```bash
java -jar JStudio.jar --cli info app.jar
java -jar JStudio.jar --cli info app.jar --stats --json
java -jar JStudio.jar --cli info app.jar -c com.example.Main
```

## Decompile

```bash
java -jar JStudio.jar --cli decompile app.jar -o src.zip              # every class, to a folder or a zip
java -jar JStudio.jar --cli decompile app.jar -c com.example.Main     # print one class
```

## Search

Takes a query of the [query language](query-dsl.md):

```bash
java -jar JStudio.jar --cli query app.jar 'FIND methods WHERE HAS call WHERE (name == "exec")' -o matches.csv
```

## Run scripts and plugins

```bash
java -jar JStudio.jar --cli run app.jar -p script.groovy
java -jar JStudio.jar --cli run app.jar -p script.js
java -jar JStudio.jar --cli run app.jar -p plugin.jar -o results.json
java -jar JStudio.jar --cli run app.jar -p plugin.jar -P key=value --export out     # write the changed classes
java -jar JStudio.jar --cli batch *.jar -p analyzer.groovy --parallel               # several targets
```

What a script can use is in the [script reference](../src/main/resources/com/tonic/script/reference/overview.md).

## Output and exit codes

The result goes to standard output, everything else to standard error, also what a script prints. With `run` and `query`
the ending of the file given with `-o` decides the format, or `-f` does.

| Exit code | Meaning |
|-----------|---------|
| 0 | Success |
| 1 | A plugin, script or target failed |
| 2 | Input that cannot be used, such as a missing file |

## Interactive mode

```bash
java -jar JStudio.jar --cli repl app.jar
```

Takes Groovy code and these commands:

| Command | Description |
|---------|-------------|
| `:load <path>` | Load a jar, class file or folder |
| `:classes [part]` | List the classes, or those whose name contains the part |
| `:methods <class>` | List the methods of a class |
| `:info <class>` | Show the details of a class |
| `:run <script>` | Run a script file |
| `:stats` | Show how many packages, classes, methods and fields there are |
| `:clear` | Clear the screen |
| `:help` | List the commands and the variables scripts can use |
| `:quit` | Exit |
