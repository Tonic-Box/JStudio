# Instructions: ir

Handlers get the instructions of a method in a form in which every value is assigned once and stands for itself, instead of a stack.
The body of a lambda is a method of its own here, with a name such as `lambda$run$0`.

```js
ir.onBinaryOp((instruction) => {
    if (instruction.op == "MUL" && instruction.right.isConstant && instruction.right.value == 0) {
        return ir.intConstant(0);
    }
});
```

A handler can return `ir.remove()` to remove an instruction whose result nobody uses, or a constant that takes the place of its result. The
constant must be of the same type.

| Function | What it does |
|---|---|
| `forEachInstruction(handler)` | Calls the handler for every instruction |
| `forEachBlock(handler)` | For every block, with `id`, `instructionCount` and `instructions` |
| `onBinaryOp(handler)`, `onUnaryOp(handler)` | For arithmetic |
| `onInvoke(handler)` | For every call |
| `onGetField(handler)`, `onPutField(handler)` | For every field read or written |
| `onConstant(handler)` | For every constant that is loaded |
| `onBranch(handler)`, `onReturn(handler)` | For every conditional jump and every return |
| `onEnd(function)` | Calls the function after all handlers |
| `remove()` | Returned by a handler, removes the instruction |
| `keep()` | Returned by a handler, keeps the instruction; the same as null |
| `constant(value, type)` | A constant of the type `int`, `long`, `float`, `double` or `string` |
| `intConstant(value)`, `longConstant(value)`, `stringConstant(value)`, `nullConstant()` | A constant of that type |

## Instructions and values

Every instruction has `type`, `blockId` and `result`, the value it makes or null.

| Type | Members |
|---|---|
| `BinaryOpInstruction` | `op` (`ADD`, `SUB`, `MUL`, ...), `left`, `right` |
| `UnaryOpInstruction` | `op`, `operand` |
| `InvokeInstruction` | `name`, `owner`, `descriptor`, `invokeType`, `args` |
| `FieldAccessInstruction` | `name`, `owner`, `descriptor`, `isStatic`, `isLoad`, `isStore`, `objectRef`, and `value` when it is written |
| `ConstantInstruction` | `value` |
| `BranchInstruction` | `condition`, `left`, `right`, `trueTarget`, `falseTarget` |
| `ReturnInstruction` | `value`, `isVoidReturn` |
| `NewInstruction` | `className` |
| `NewArrayInstruction` | `elementType` |
| `TypeCheckInstruction` | `targetType`, `operand`, `isCast`, `isInstanceOf` |

A value has `type`, `irType` and `isConstant`. A constant has `value` and `constantType` too, every other value `id` and `name`.
