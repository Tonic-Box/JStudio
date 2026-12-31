# The Attached Program: live

`live` is null unless JStudio is attached to a running program.

```js
if (live != null) {
    live.threads().forEach((thread) => log(thread.name, thread.state));
    live.deadlocks().forEach((ring) => warn(ring.join(" -> ")));
}
```

| Function | What it does |
|---|---|
| `threads()` | The threads with `id`, `name` and `state` |
| `deadlocks()` | Groups of threads that wait for each other |
| `captureLoads(on)` | Whether classes the program loads from now on are captured |
| `redefineFromProject(class)` | Puts the project's version of a class into the program |
