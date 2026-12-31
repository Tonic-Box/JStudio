# Calls: callgraph

```js
for (let caller of callgraph.getCallers("com/example/Service.process")) {
    log(caller.fullName);
}

callgraph.findMethods({owner: "com/example/*", name: "*"}).forEach((method) => {
    log(method.fullName, callgraph.getCallees(method).length);
});
```

| Function | What it gives |
|---|---|
| `getCallers(method)`, `getCallees(method)` | The methods that call it, and those it calls |
| `getTransitiveCallers(method)`, `getTransitiveCallees(method)` | The same over any number of steps |
| `getReachableFrom(methods)` | What a method, or an array of them, can lead to |
| `canReach(from, to)` | Whether a call can lead from one to the other |
| `findMethods(filter)` | Methods of the project by `name` and `owner`, or those a function gives true for |
| `getAllMethods()` | All methods of the project |
| `findEntryPoints()` | `main` methods, static initializers and constructors nothing calls |
| `findDeadMethods()` | Methods nothing in the project calls |
| `methodCount()`, `edgeCount()` | The size of the graph |
| `build()` | Makes the graph now instead of when it is first needed |

A method has `className`, `owner`, `name`, `desc`, `signature` and `fullName`. Calls through reflection are not in the graph.
