// @name: Count Method Calls

// Changes nothing, so "no changes" is the expected end.
let counts = {};
ast.onMethodCall((call) => {
    let called = (call.owner || "?") + "." + call.name;
    counts[called] = (counts[called] || 0) + 1;
});
ast.onEnd(() => {
    for (let called in counts) {
        log(counts[called] + "  " + called);
    }
});
