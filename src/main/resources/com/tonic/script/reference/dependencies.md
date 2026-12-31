# Class Dependencies: dependencies

```js
log(dependencies.getDependencies("com/example/Service").join("\n"));

for (let cycle of dependencies.findCycles()) {
    warn("Cycle: " + cycle.join(" -> "));
}
```

| Function | What it gives |
|---|---|
| `getDependencies(class)`, `getDependents(class)` | The classes it needs, and those that need it |
| `getTransitiveDeps(class)`, `getTransitiveDependents(class)` | The same over any number of steps |
| `dependsOn(user, used)`, `transitivelyDependsOn(user, used)` | Whether one needs the other |
| `findCycles()` | Groups of classes that need each other |
| `findLeafClasses()` | Classes that need no other class of the project |
| `findRootClasses()` | Classes no other class needs |
| `getClassesInPackage(name)` | The classes directly in a package |
| `getNode(class)`, `getAllNodes()` | Classes with their details |
| `classCount()`, `edgeCount()` | The size of the graph |
| `build()` | Makes the graph now instead of when it is first needed |

Classes are given as names. A node has `className`, `isInPool`, `dependencyCount`, `dependentCount` and `outgoingDependencies`, each with `from`, `to` and
`type`.
