# Examples

The editor's list holds more of them.

## Look for problems

```js
// @name: Find Problems

strings.findSecrets().forEach((text) => results.add({type: "secret", where: text.className, what: text.value}));
patterns.findMethodCalls("java/lang/Runtime.exec").forEach((found) => results.add({type: "starts a program", where: found.className + "." + found.methodName, what: found.description}));
project.findMethods({name: "process"}).filter((method) => method.hasCode).forEach((method) => {
    dataflow.build(method);
    if (dataflow.taintAnalysis().length > 0) {
        results.add({type: "unchecked data", where: method.fullName, what: "reaches a dangerous call"});
    }
});
log(results.count() + " findings");
```

## Methods nothing calls

```js
// @name: List Unused Methods

for (let method of callgraph.findDeadMethods()) {
    let declared = project.getMethod(method.className, method.signature);
    if (declared != null && !declared.isPublic && method.name != "<clinit>") {
        results.add({class: method.className, method: method.signature});
    }
}
```

## Turn off logging

```groovy
// @name: Turn Off Debug Output

ast.onFieldAccess { access ->
    if (access.name == "DEBUG" && access.valueType == "boolean" && access.parent?.type == "IfStmt") {
        return ast.factory.boolLit(false)
    }
    ast.keep()
}
```
