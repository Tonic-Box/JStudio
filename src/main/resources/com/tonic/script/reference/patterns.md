# Code Search: patterns

```js
patterns.findMethodCalls("java/io/PrintStream.print*").forEach((found) => {
    log(found.className + "." + found.methodName, found.description);
});
log(patterns.count({type: "new", pattern: "StringBuilder"}) + " string builders");
```

| Function | What it finds |
|---|---|
| `findMethodCalls(pattern)` | Calls; the pattern is a class, or a class and a method as in `java/util/List.add` |
| `findFieldAccesses(pattern)` | Fields read or written; the pattern is a field, or a class and a field |
| `findAllocations(class)` | `new` |
| `findCasts(class)`, `findInstanceOf(class)` | Casts and tests of a type |
| `findNullChecks()` | Comparisons with null |
| `findThrows()` | Exceptions that are thrown |
| `findAll(filter)` | Any of these, with `type` as `method`, `field`, `new`, `cast`, `instanceof`, `null` or `throw`, and `pattern` |
| `count(filter)` | How many `findAll` finds |
| `setLimit(count)` | Where a search stops; 1000 unless changed |

A class can be named with or without its package, and `*` stands for any text. What is found has `className`, `methodName`, `methodDesc` and
`description`.
