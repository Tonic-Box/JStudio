// @name: Fold Constant Additions

ir.onBinaryOp((instruction) => {
    let left = instruction.left;
    let right = instruction.right;
    if (instruction.op != "ADD" || left.constantType != "int" || right.constantType != "int") {
        return;
    }

    let sum = left.value + right.value;
    if (sum >= -2147483648 && sum <= 2147483647) {
        log("Folding " + left.value + " + " + right.value);
        return ir.intConstant(sum);
    }
});
