# Simulation: simulation

A method is followed without running it. Values that are known, such as constants and what is computed from them, are worked out. All others stay
`unknown`, and both ways of a branch on them are followed.

```js
simulation.load("com/example/Service.process");
simulation.onInvoke((call) => log("calls " + call.owner + "." + call.name));
simulation.onBranch((branch) => {
    if (branch.taken != null) {
        log("this condition is always " + branch.taken);
    }
});
log(simulation.run() + " instructions");
```

| Function | What it does |
|---|---|
| `load(method)` | Reads a method and goes to its beginning |
| `run()` | Goes on to the end and gives the number of instructions |
| `step()` | Goes one instruction on, and gives false at the end |
| `stop()` | Called by a handler, ends `run` after this instruction; so does returning false |
| `reset()` | Goes back to the beginning |
| `onInstruction(handler)` and `onInvoke`, `onFieldRead`, `onFieldWrite`, `onBranch` | Calls the handler on the way |
| `clearCallbacks()` | Forgets all handlers |
| `getState()` | The results so far by the names of the values |
| `getCurrentInstruction()`, `getCurrentBlock()` | Where it is, or null at the end |
| `getBlocks()` | The blocks of the method |
| `trace()` | Everything on the way, with `blockId`, `instrIndex` and `instruction` |

Instructions are as described for `ir`, with `instrIndex` and `known`, the result if it is known. A branch also has `taken`, which is null when either way is
possible.
