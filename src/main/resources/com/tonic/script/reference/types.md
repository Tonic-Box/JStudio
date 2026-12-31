# Types in a Method: types

This looks at one method, which has to be named first.

```js
types.analyze("com/example/Service.process");
log("returns " + types.getReturnType());
types.getParameterTypes().forEach((parameter) => log(parameter.index, parameter.name, parameter.type));
types.findCasts().forEach((cast) => log("casts to " + cast.targetType));
```

| Function | What it gives |
|---|---|
| `analyze(method)` | Reads a method; the functions below are about it |
| `getReturnType()` | Its return type |
| `getParameterTypes()` | Its parameters with `index`, `name` and `type` |
| `getVariables()` | The parameters and all values it makes, as described for `ir` |
| `getType(variable)` | The type of a value, given by itself, its `id` or its `name` |
| `findByType(type)` | Values whose type contains a text, with `variable`, `instruction` and `blockId` |
| `findCasts()`, `findInstanceOf()`, `findAllocations()` | The instructions that do it, as described for `ir` |
| `getInvocationReturnTypes()` | The calls, each with `returnType` and `inferredType` |
