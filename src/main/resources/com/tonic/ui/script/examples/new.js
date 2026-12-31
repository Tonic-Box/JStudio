// @name: New Script

ast.onMethodCall((call, target) => {
    log(target.className + "." + target.methodName + " calls " + call.owner + "." + call.name);
    // Return ast.remove() to remove the call, or another node to replace it.
});
