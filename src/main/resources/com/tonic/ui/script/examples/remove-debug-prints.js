// @name: Remove Debug Prints

ast.onMethodCall((call) => {
    if (call.owner == "java/io/PrintStream" && (call.name == "println" || call.name == "print")) {
        return ast.remove();
    }
});
