# New Code: ast.factory

These functions make nodes for a handler to return or to put into another node. Where they want an expression, a plain number, text,
true, false or null does as well.

```js
ast.onMethodCall((call) => {
    if (call.owner == "java/lang/String" && call.name == "toLowerCase" && call.args.length == 0) {
        return ast.factory.methodCall(call.receiver, "toUpperCase");
    }
});

ast.onReturn((node) => {
    if (node.valueType == null && node.value != null && node.value.valueType == "int") {
        return node.withValue(ast.factory.staticCall("java/lang/Math", "abs", node.value));
    }
});
```

| Function | What it makes |
|---|---|
| `intLit(value)` and `longLit`, `floatLit`, `doubleLit`, `boolLit`, `stringLit` | A literal |
| `nullLit()` | `null` |
| `intLiteral(value)`, `boolLiteral(value)`, `stringLiteral(value)`, `nullLiteral()` | The same under longer names |
| `varRef(name, type)` | A variable of the method |
| `intVar(name)`, `boolVar(name)` | A variable of that type |
| `add(a, b)` and `sub`, `mul`, `div`, `mod` | Arithmetic |
| `eq(a, b)` and `ne`, `lt`, `le`, `gt`, `ge` | A comparison |
| `and(a, b)`, `or(a, b)`, `not(a)` | Logic; `not` turns a comparison around |
| `binary(a, operator, b)` | Any operation with two sides, such as `binary(a, "<<", 2)` |
| `ternary(condition, a, b)` | `condition ? a : b` |
| `neg(a)` and `preIncr`, `postIncr`, `preDecr`, `postDecr` | `-a`, `++a`, `a++`, `--a` and `a--` |
| `assign(variable, value)` | An assignment |
| `methodCall(receiver, name, ...)` | A call; the method must exist in the type of the receiver |
| `staticCall(className, name, ...)` | A call of a static method |
| `fieldAccess(receiver, name)`, `staticField(className, name)` | A field |
| `block(...)` | Statements in braces |
| `ifStmt(condition, then)`, `ifElse(condition, then, otherwise)` | An `if` |
| `whileLoop(condition, body)` | A loop |
| `returnStmt(value)`, `returnVoid()` | A `return` |
| `throwStmt(value)`, `breakStmt()`, `continueStmt()` | The statement of that name |
| `exprStmt(expression)` | An expression as a statement |
