# Overview

A script looks through the open project or changes it. It runs once, from top to bottom. On the way it can hand over
handlers, such as the one below. When the script itself is done, JStudio calls the handlers for the classes chosen next
to "Changes in:".

```js
ast.onMethodCall((call, target) => {
    if (call.owner == "java/io/PrintStream" && call.name == "println") {
        log("Removing a print from " + target.className + "." + target.methodName);
        return ast.remove();
    }
});
```

- What a handler returns decides what happens to the part of the code it was called for. Nothing or null keeps it,
  `ast.remove()` removes it, and another node takes its place.
- The second argument names the class and method being worked on: `className`, `simpleClassName`, `packageName`,
  `methodName` and `methodDescriptor`.
- `onEnd` takes a function that is called after all handlers, for a result or a summary.

## Changes

All changes of a run are applied together when it ends. A script that fails or is stopped changes nothing. A run that
changed something is one entry in the History tab, where it can be taken back.

A changed method is compiled again and checked. If that does not work, for example because a class it needs is not in
the project, the method stays as it was, the console says why, and the rest of the run goes on.

## What a script can use

| Name | What it is for |
|---|---|
| `ast` | Change methods as Java code |
| `ir` | Change methods instruction by instruction |
| `annotations` | Look at annotations and remove them |
| `project` | Classes, methods, fields and where they are used |
| `callgraph` | Which method calls which |
| `dataflow` | Where the values of a method go |
| `dependencies` | Which class needs which |
| `patterns` | Search the code of all classes |
| `strings` | The texts in the code |
| `types` | The types of the values in a method |
| `simulation` | Follow a method without running it |
| `results` | Collect findings, show them as a table, write them to a file |
| `pipeline` | Run named steps one after the other |
| `live` | The attached program |

## Naming classes and methods

Functions that want a class take its name with dots or slashes, or a class object. Those that want a method take
`com/example/Service.process`, with the descriptor behind it if there are several of that name, or a method object. Without a
descriptor the first method of that name is taken where only one can be used, and all of them otherwise.

In a pattern, `*` stands for any text.

## Files

Scripts are kept in `.yabr/scripts` in your home directory. Two comments can stand at their beginning:

```js
// @name: List Unused Methods
// @description: Methods that nothing in the project calls
callgraph.findDeadMethods().forEach((method) => log(method.fullName));
```
