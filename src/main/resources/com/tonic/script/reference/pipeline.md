# Steps: pipeline

```js
pipeline.stage("find", (shared) => {
    shared.found = strings.findUrls();
    return shared.found.length;
}).stage("report", (shared) => shared.found.forEach((text) => log(text.value)));
pipeline.run();
log(pipeline.getStatus().status);
```

| Function | What it does |
|---|---|
| `stage(name, function)` | Adds a step |
| `run()` | Runs the steps in order and gives the result of the last one |
| `setStopOnError(stops)` | Whether the steps after a failed one are skipped; true unless changed |
| `setContext(value)`, `getContext()` | What every step gets as its argument; an empty object unless changed |
| `getStages()` | The steps with `index`, `name`, `status`, `executionTimeMs` and `error` |
| `getResults()` | What each finished step returned, by its name |
| `getStatus()` | `status` and `totalStages`, and how many are `completed`, `failed`, `skipped`, `pending` or `running` |
| `getTotalTime()` | The time taken in milliseconds |
| `clear()` | Removes all steps |
| `create()` | Another pipeline |
