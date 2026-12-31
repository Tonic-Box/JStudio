# Java Code: ast

Handlers get the parts of a method as they stand in the decompiled source. The body of a lambda belongs to the method it is
written in.

```js
ast.onIf((node) => {
    let condition = node.condition;
    if (condition.type == "FieldAccessExpr" && condition.name == "DEBUG") {
        return ast.remove();
    }
});

ast.onBinaryExpr((node) => {
    if (node.op == "*" && node.right.isConstant && node.right.value == 2) {
        return ast.factory.add(node.left, node.left);
    }
});
```

| Function | What it does |
|---|---|
| `onMethodCall(handler)` | Calls the handler for every method call |
| `onFieldAccess(handler)` | For every field read or written |
| `onBinaryExpr(handler)` | For every operation with two sides, assignments and comparisons included |
| `onUnaryExpr(handler)` | For every operation with one side |
| `onIf(handler)` | For every `if` |
| `onReturn(handler)` | For every `return` |
| `onEnd(function)` | Calls the function after all handlers |
| `remove()` | Returned by a handler, removes the node |
| `keep()` | Returned by a handler, keeps the node; the same as null |
| `validate(node)` | Checks a node and gives `valid` and `errors` |
| `isNumeric(type)` and `isIntegral`, `isPrimitive`, `isReference`, `isVoid`, `isBoxedType` | Tests a type name such as `int` or `java.lang.String` |
| `box(type)`, `unbox(type)` | Gives `java.lang.Integer` for `int` and the other way round, or null |
| `getSimpleName(type)` | The name without the package |
| `factory` | Makes nodes, see "New Code" |

## Every node

| Member | What it is |
|---|---|
| `type` | The kind of node, such as `MethodCallExpr` |
| `parent` | The node around it, or null |
| `valueType` | The type an expression has |
| `getChildren()` | The nodes directly inside |
| `walk(function)` | Calls the function for the node and everything inside |
| `findAll(type, test)`, `findFirst(type, test)` | Nodes of a type inside, the test is optional |
| `findAncestor(type)` | The closest node of a type around it |
| `clone()` | A copy that can be put elsewhere |
| `replaceWith(node)`, `remove()` | Changes the code right away, for nodes other than the handler's own |

Every `withX(...)` below changes that part of the node and gives the node back. Plain numbers, texts, true, false and null can stand
for literals.

| Type | Members |
|---|---|
| `MethodCallExpr` | `name`, `owner`, `descriptor`, `isStatic`, `receiver`, `args`; `super(...)` and `this(...)` are calls of that name |
| `FieldAccessExpr` | `name`, `owner`, `isStatic`, `receiver` |
| `NewExpr` | `className`, `args` |
| `BinaryExpr` | `op`, `left`, `right`, `isComparison`, `isLogical`, `isAssignment`, `withLeft`, `withRight` |
| `UnaryExpr` | `op`, `operand`, `isPrefix`, `withOperand` |
| `TernaryExpr` | `condition`, `thenExpr`, `elseExpr`, `withCondition`, `withThenExpr`, `withElseExpr` |
| `LiteralExpr` | `value`, `isNull`, `isString`, `isNumeric`, `isConstant` |
| `VarRefExpr` | `name` |
| `IfStmt` | `condition`, `thenBranch`, `elseBranch`, `withCondition`, `withThenBranch`, `withElseBranch` |
| `WhileStmt` | `condition`, `body`, `withCondition`, `withBody` |
| `ReturnStmt` | `value`, `withValue` |
| `BlockStmt` | `statements` |
| `ExprStmt` | `expression` |

These types have no members of their own: `CastExpr`, `InstanceOfExpr`, `ArrayAccessExpr`, `ArrayInitExpr`, `NewArrayExpr`, `ThisExpr`,
`LambdaExpr`, `MethodRefExpr`, `ClassExpr`, `SwitchExpr`, `DoWhileStmt`, `ForStmt`, `ForEachStmt`, `VarDeclStmt`, `ThrowStmt`,
`TryCatchStmt`, `SwitchStmt`, `SynchronizedStmt`, `LabeledStmt`, `BreakStmt` and `ContinueStmt`.

```js
ast.onReturn((node) => {
    node.findAll("MethodCallExpr", (call) => call.name == "trim").forEach((call) => log("trims in a return", call.owner));
    if (node.value != null && node.value.type == "LiteralExpr" && node.value.isNull) {
        return node.withValue("");
    }
});
```
