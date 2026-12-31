# Groovy

Choose Groovy next to "Language:" to write a script in Groovy. The helpers are the same as in the JStudio language, called with
closures instead of arrow functions.

```groovy
ast.onReturn { node, target ->
    if (node.value?.type == "LiteralExpr") {
        println "${target.className}.${target.methodName} returns ${node.value.value}"
    }
    ast.keep()
}
```

- A closure returns the value of its last line. End a handler with `ast.keep()`, `ir.keep()` or `annotations.keep()` if that line
  could give a node or a constant and nothing is to be changed.
- `target` is the class and method being worked on.
- `log`, `warn`, `error`, `print`, `println` and `printf` write to the console.
- A Groovy script can do everything a Java program can. Only run scripts you trust. When a plugin wants to run one, JStudio shows it
  to you and asks first.

## The plugin interface

These variables are what plugins and the scripts of the command line get. Two of them take the place of a helper with the same
name, which is still there in `helpers`.

| Name | What it is |
|---|---|
| `project` | The classes, methods and fields of the project; the helper is `helpers.project` |
| `results` | Where analyzers put findings; the helper is `helpers.results` |
| `analysis` | Call graph, dependencies, usages, searches, data flow and simulation |
| `yabr` | Decompiled source, bytecode and the library behind JStudio |
| `config`, `exportDir`, `context` | Settings, the folder for files, and everything a plugin can use |
| `helpers` | All helpers by name |

```groovy
project.classes.findAll { it.interface }.each { println it.name }

helpers.project.findMethods([returns: "Ljava/lang/String;"]).each { println it.fullName }
```
