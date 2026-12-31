# Findings: results

What a script adds here is shown as a table in the console when it ends.

```js
project.forEachMethod((method) => {
    if (method.hasCode && method.codeLength > 5) {
        results.add({type: "long method", method: method.fullName, size: method.codeLength});
    }
});
log(results.summary());
results.exportCsv("long-methods.csv");
```

| Function | What it does |
|---|---|
| `add(finding)` | Adds an object, whose members become the columns, or a plain value |
| `count()`, `all()`, `clear()` | How many there are, all of them, and removing them |
| `filter(test)` | The findings a function gives true for |
| `sortBy(key)`, `unique(key)`, `groupBy(key)` | Sorts, takes the first of each and groups by what a function gives |
| `summary()` | An object with `total` and `byType`, counted by the member `type` |
| `toTable()` | The table as text |
| `exportJson(file)`, `exportCsv(file)` | Writes the findings and gives the full path |

A file name without a folder means `.yabr/scripts/export` in your home directory. Scripts that a plugin runs cannot write anywhere else.
