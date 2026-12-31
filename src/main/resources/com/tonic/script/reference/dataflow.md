# Data Flow: dataflow

This looks at one method, which has to be named first.

```js
dataflow.build("com/example/Service.process");
for (let flow of dataflow.taintAnalysis("params", "invokes")) {
    log(flow.source.description + " reaches " + flow.sink.description);
}
```

| Function | What it gives |
|---|---|
| `build(method)` | Reads a method; the functions below are about it |
| `getNodes()`, `getEdges()` | The values and how they flow |
| `getNodesByType(type)` | Values of a type, such as `PARAM`, `CONSTANT` or `INVOKE_RESULT` |
| `getParams()`, `getInvokes()` | The parameters and the results of calls |
| `getSources()`, `getSinks()` | Where unchecked data could come in, and where it could do harm |
| `getReachable(node)`, `getFlowingInto(node)` | What a value reaches, and what reaches it |
| `flowsTo(source, sink)` | Whether one reaches the other |
| `taintAnalysis(sources, sinks)` | Pairs of `source` and `sink` of which one reaches the other |
| `nodeCount()`, `edgeCount()` | The size of the graph |

`taintAnalysis` takes arrays of nodes. `"params"` stands for all parameters and `"invokes"` for all arguments of calls. Without arguments it takes
`getSources()` and `getSinks()`.

A node has `id`, `type`, `name`, `description`, `blockId`, `instrIndex`, `isSource` and `isSink`; an edge has `source`, `target`, `sourceId`, `targetId` and
`type`.
