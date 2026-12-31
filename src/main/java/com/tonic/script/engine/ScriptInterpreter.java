package com.tonic.script.engine;

import com.tonic.util.Failures;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Runs parsed scripts. Functions a script hands over can be called after it has ended. */
public final class ScriptInterpreter implements ScriptAST.Visitor<ScriptValue>
{

    private enum Flow
    {
        NEXT,
        BREAK,
        CONTINUE,
        RETURN
    }

    @Getter
    private final ScriptContext globals = new ScriptContext(null);
    private final Runnable checkpoint;
    private ScriptContext scope = globals;
    private Flow flow = Flow.NEXT;
    private ScriptValue returned = ScriptValue.NULL;
    private int loops;

    /**
     * Creates an interpreter.
     *
     * @param checkpoint run before every round of a loop and every function call; a CancellationException from it ends the script
     */
    public ScriptInterpreter(Runnable checkpoint)
    {
        this.checkpoint = checkpoint;
    }

    /**
     * Runs a script.
     *
     * @param statements the script
     * @throws ScriptException if it fails
     */
    public void run(List<ScriptAST> statements)
    {
        try
        {
            execute(statements);
        }
        finally
        {
            flow = Flow.NEXT;
        }
    }

    private void execute(List<ScriptAST> statements)
    {
        for (ScriptAST statement : statements)
        {
            evaluate(statement);
            if (flow != Flow.NEXT)
            {
                return;
            }
        }
    }

    private ScriptValue evaluate(ScriptAST node)
    {
        try
        {
            return node.accept(this);
        }
        catch (CancellationException e)
        {
            throw e;
        }
        catch (ScriptException e)
        {
            if (e.getLine() > 0 || node.getLine() == 0)
            {
                throw e;
            }
            throw new ScriptException(e.getMessage(), node.getLine(), e.getValue(), e.getCause());
        }
        catch (RuntimeException e)
        {
            throw new ScriptException(Failures.describe(e), node.getLine(), null, e);
        }
    }

    private void evaluateIn(ScriptContext inner, Runnable work)
    {
        ScriptContext outer = scope;
        scope = inner;
        try
        {
            work.run();
        }
        finally
        {
            scope = outer;
        }
    }

    private ScriptValue call(ScriptAST.ArrowFunctionExpr function, ScriptContext closure, List<ScriptValue> arguments)
    {
        checkpoint.run();
        ScriptContext caller = scope;
        int callersLoops = loops;
        scope = new ScriptContext(closure);
        loops = 0;
        try
        {
            List<String> parameters = function.getParameters();
            for (int index = 0; index < parameters.size(); index++)
            {
                scope.declare(parameters.get(index), index < arguments.size() ? arguments.get(index) : ScriptValue.NULL, false);
            }

            ScriptValue value = evaluate(function.getBody());
            return flow == Flow.RETURN ? returned : value;
        }
        finally
        {
            flow = Flow.NEXT;
            loops = callersLoops;
            scope = caller;
        }
    }

    @Override
    public ScriptValue visitLiteral(ScriptAST.LiteralExpr node)
    {
        return ScriptValue.of(node.getValue());
    }

    @Override
    public ScriptValue visitIdentifier(ScriptAST.IdentifierExpr node)
    {
        return scope.get(node.getName());
    }

    @Override
    public ScriptValue visitArrayLiteral(ScriptAST.ArrayLiteralExpr node)
    {
        return ScriptValue.array(node.getElements().stream().map(this::evaluate).collect(Collectors.toCollection(ArrayList::new)));
    }

    @Override
    public ScriptValue visitObjectLiteral(ScriptAST.ObjectLiteralExpr node)
    {
        ScriptObject object = new ScriptObject();
        node.getMembers().forEach((name, member) -> object.value(name, evaluate(member)));
        return ScriptValue.of(object);
    }

    @Override
    public ScriptValue visitBinary(ScriptAST.BinaryExpr node)
    {
        ScriptValue left = evaluate(node.getLeft());
        switch (node.getOperator())
        {
            case "&&":
                return left.asBoolean() ? evaluate(node.getRight()) : left;
            case "||":
                return left.asBoolean() ? left : evaluate(node.getRight());
            default:
                return combine(left, node.getOperator(), evaluate(node.getRight()));
        }
    }

    private static ScriptValue combine(ScriptValue left, String operator, ScriptValue right)
    {
        switch (operator)
        {
            case "+":
                return left.isString() || right.isString() ? ScriptValue.string(left.asString() + right.asString()) : ScriptValue.number(left.asNumber() + right.asNumber());
            case "-":
                return ScriptValue.number(left.asNumber() - right.asNumber());
            case "*":
                return ScriptValue.number(left.asNumber() * right.asNumber());
            case "/":
                return ScriptValue.number(left.asNumber() / right.asNumber());
            case "%":
                return ScriptValue.number(left.asNumber() % right.asNumber());
            case "==":
                return ScriptValue.bool(left.equals(right));
            case "!=":
                return ScriptValue.bool(!left.equals(right));
            default:
                return ScriptValue.bool(isOrdered(left, operator, right));
        }
    }

    private static boolean isOrdered(ScriptValue left, String operator, ScriptValue right)
    {
        boolean texts = left.isString() && right.isString();
        if (!texts && (Double.isNaN(left.asNumber()) || Double.isNaN(right.asNumber())))
        {
            return false;
        }

        int order = texts ? left.asString().compareTo(right.asString()) : Double.compare(left.asNumber(), right.asNumber());
        switch (operator)
        {
            case "<":
                return order < 0;
            case "<=":
                return order <= 0;
            case ">":
                return order > 0;
            default:
                return order >= 0;
        }
    }

    @Override
    public ScriptValue visitUnary(ScriptAST.UnaryExpr node)
    {
        ScriptValue operand = evaluate(node.getOperand());
        if ("!".equals(node.getOperator()))
        {
            return ScriptValue.bool(!operand.asBoolean());
        }
        return operand.isNumber() && operand.asExactNumber() instanceof Long ? ScriptValue.of(-operand.asLong()) : ScriptValue.number(-operand.asNumber());
    }

    @Override
    public ScriptValue visitCall(ScriptAST.CallExpr node)
    {
        ScriptValue callee = evaluate(node.getCallee());
        if (!callee.isFunction())
        {
            throw new ScriptException(nameOf(node.getCallee()) + " is not a function");
        }
        return callee.asFunction().call(node.getArguments().stream().map(this::evaluate).collect(Collectors.toCollection(ArrayList::new)));
    }

    private static String nameOf(ScriptAST node)
    {
        if (node instanceof ScriptAST.MemberAccessExpr)
        {
            ScriptAST.MemberAccessExpr access = (ScriptAST.MemberAccessExpr) node;
            return nameOf(access.getObject()) + "." + access.getMember();
        }
        return node instanceof ScriptAST.IdentifierExpr ? ((ScriptAST.IdentifierExpr) node).getName() : "The value";
    }

    @Override
    public ScriptValue visitMemberAccess(ScriptAST.MemberAccessExpr node)
    {
        ScriptValue object = evaluate(node.getObject());
        return node.isOptional() && object.isNull() ? object : member(object, node.getMember());
    }

    private static ScriptValue member(ScriptValue object, String name)
    {
        switch (object.getType())
        {
            case STRING:
                return StringMembers.of(object.asString(), name);
            case ARRAY:
                return ArrayMembers.of(object, name);
            case OBJECT:
                return object.asObject().get(name);
            default:
                throw new ScriptException("Cannot read '" + name + "' of " + object.describe());
        }
    }

    private static void setMember(ScriptValue object, String name, ScriptValue value)
    {
        if (!object.isObject())
        {
            throw new ScriptException("Cannot set '" + name + "' of " + object.describe());
        }
        object.asObject().set(name, value);
    }

    @Override
    public ScriptValue visitIndex(ScriptAST.IndexExpr node)
    {
        return element(evaluate(node.getContainer()), evaluate(node.getIndex()));
    }

    private static ScriptValue element(ScriptValue container, ScriptValue index)
    {
        if (container.isArray() && index.isNumber())
        {
            List<ScriptValue> elements = container.asArray();
            return isWithin(index.asInt(), elements.size()) ? elements.get(index.asInt()) : ScriptValue.NULL;
        }
        if (container.isString() && index.isNumber())
        {
            String text = container.asString();
            return isWithin(index.asInt(), text.length()) ? ScriptValue.of(text.charAt(index.asInt())) : ScriptValue.NULL;
        }
        return member(container, index.asString());
    }

    private static boolean isWithin(int index, int size)
    {
        return index >= 0 && index < size;
    }

    private static void setElement(ScriptValue container, ScriptValue index, ScriptValue value)
    {
        if (!container.isArray())
        {
            setMember(container, index.asString(), value);
            return;
        }

        List<ScriptValue> elements = container.asArray();
        int position = index.asInt();
        if (position == elements.size())
        {
            elements.add(value);
        }
        else if (isWithin(position, elements.size()))
        {
            elements.set(position, value);
        }
        else
        {
            throw new ScriptException("Index " + position + " is outside the array, which has " + elements.size() + " elements");
        }
    }

    @Override
    public ScriptValue visitArrowFunction(ScriptAST.ArrowFunctionExpr node)
    {
        ScriptContext closure = scope;
        ScriptFunction function = arguments -> call(node, closure, arguments);
        return ScriptValue.of(function);
    }

    @Override
    public ScriptValue visitTernary(ScriptAST.TernaryExpr node)
    {
        return evaluate(evaluate(node.getCondition()).asBoolean() ? node.getThenBranch() : node.getElseBranch());
    }

    @Override
    public ScriptValue visitAssignment(ScriptAST.AssignmentExpr node)
    {
        Place place = placeOf(node.getTarget());
        String operator = node.getOperator();
        ScriptValue value = evaluate(node.getValue());
        if (!"=".equals(operator))
        {
            value = combine(place.read.get(), operator.substring(0, 1), value);
        }
        place.write.accept(value);
        return value;
    }

    @Override
    public ScriptValue visitUpdate(ScriptAST.UpdateExpr node)
    {
        Place place = placeOf(node.getOperand());
        ScriptValue before = ScriptValue.number(place.read.get().asNumber());
        ScriptValue after = combine(before, node.getOperator().substring(0, 1), ScriptValue.number(1));
        place.write.accept(after);
        return node.isPrefix() ? after : before;
    }

    private Place placeOf(ScriptAST target)
    {
        if (target instanceof ScriptAST.IdentifierExpr)
        {
            String name = ((ScriptAST.IdentifierExpr) target).getName();
            return new Place(() -> scope.get(name), value -> scope.set(name, value));
        }
        if (target instanceof ScriptAST.MemberAccessExpr)
        {
            ScriptValue object = evaluate(((ScriptAST.MemberAccessExpr) target).getObject());
            String name = ((ScriptAST.MemberAccessExpr) target).getMember();
            return new Place(() -> member(object, name), value -> setMember(object, name, value));
        }
        ScriptValue container = evaluate(((ScriptAST.IndexExpr) target).getContainer());
        ScriptValue index = evaluate(((ScriptAST.IndexExpr) target).getIndex());
        return new Place(() -> element(container, index), value -> setElement(container, index, value));
    }

    @Override
    public ScriptValue visitExpressionStmt(ScriptAST.ExpressionStmt node)
    {
        evaluate(node.getExpression());
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitVarDecl(ScriptAST.VarDeclStmt node)
    {
        scope.declare(node.getName(), node.getInitializer() == null ? ScriptValue.NULL : evaluate(node.getInitializer()), node.isConstant());
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitIf(ScriptAST.IfStmt node)
    {
        ScriptAST branch = evaluate(node.getCondition()).asBoolean() ? node.getThenBranch() : node.getElseBranch();
        return branch == null ? ScriptValue.NULL : evaluate(branch);
    }

    @Override
    public ScriptValue visitReturn(ScriptAST.ReturnStmt node)
    {
        returned = node.getValue() == null ? ScriptValue.NULL : evaluate(node.getValue());
        flow = Flow.RETURN;
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitBlock(ScriptAST.BlockStmt node)
    {
        evaluateIn(new ScriptContext(scope), () -> execute(node.getStatements()));
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitWhile(ScriptAST.WhileStmt node)
    {
        boolean goesOn = true;
        while (goesOn && evaluate(node.getCondition()).asBoolean())
        {
            goesOn = runsRound(node.getBody());
        }
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitDoWhile(ScriptAST.DoWhileStmt node)
    {
        boolean goesOn;
        do
        {
            goesOn = runsRound(node.getBody());
        }
        while (goesOn && evaluate(node.getCondition()).asBoolean());
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitFor(ScriptAST.ForStmt node)
    {
        evaluateIn(new ScriptContext(scope), () ->
        {
            evaluateIfPresent(node.getInit());
            while ((node.getCondition() == null || evaluate(node.getCondition()).asBoolean()) && runsRound(node.getBody()))
            {
                evaluateIfPresent(node.getUpdate());
            }
        });
        return ScriptValue.NULL;
    }

    private void evaluateIfPresent(ScriptAST node)
    {
        if (node != null)
        {
            evaluate(node);
        }
    }

    @Override
    public ScriptValue visitForEach(ScriptAST.ForEachStmt node)
    {
        for (ScriptValue item : itemsOf(evaluate(node.getIterable()), node.isOverKeys()))
        {
            ScriptContext round = new ScriptContext(scope);
            round.declare(node.getVariable(), item, node.isConstant());
            boolean[] goesOn = new boolean[1];
            evaluateIn(round, () -> goesOn[0] = runsRound(node.getBody()));
            if (!goesOn[0])
            {
                break;
            }
        }
        return ScriptValue.NULL;
    }

    private static List<ScriptValue> itemsOf(ScriptValue iterable, boolean keys)
    {
        if (iterable.isObject())
        {
            ScriptObject object = iterable.asObject();
            return object.names().stream().map(name -> keys ? ScriptValue.string(name) : object.get(name)).collect(Collectors.toList());
        }

        List<ScriptValue> items = iterable.isString() ? iterable.asString().chars().mapToObj(character -> ScriptValue.of((char) character)).collect(Collectors.toList()) : List.copyOf(iterable.asArray());
        return keys ? IntStream.range(0, items.size()).mapToObj(ScriptValue::number).collect(Collectors.toList()) : items;
    }

    private boolean runsRound(ScriptAST body)
    {
        checkpoint.run();
        loops++;
        try
        {
            evaluate(body);
        }
        finally
        {
            loops--;
        }

        boolean goesOn = flow == Flow.NEXT || flow == Flow.CONTINUE;
        if (flow != Flow.RETURN)
        {
            flow = Flow.NEXT;
        }
        return goesOn;
    }

    @Override
    public ScriptValue visitBreak(ScriptAST.BreakStmt node)
    {
        return leaveRound(Flow.BREAK, "break");
    }

    @Override
    public ScriptValue visitContinue(ScriptAST.ContinueStmt node)
    {
        return leaveRound(Flow.CONTINUE, "continue");
    }

    private ScriptValue leaveRound(Flow how, String keyword)
    {
        if (loops == 0)
        {
            throw new ScriptException("'" + keyword + "' stands outside of a loop");
        }
        flow = how;
        return ScriptValue.NULL;
    }

    @Override
    public ScriptValue visitTry(ScriptAST.TryStmt node)
    {
        try
        {
            evaluate(node.getTryBlock());
        }
        catch (ScriptException e)
        {
            if (node.getCatchBlock() == null)
            {
                throw e;
            }
            ScriptContext handler = new ScriptContext(scope);
            if (node.getCatchParameter() != null)
            {
                handler.declare(node.getCatchParameter(), e.getValue() != null ? e.getValue() : ScriptValue.string(e.getMessage()), false);
            }
            evaluateIn(handler, () -> evaluate(node.getCatchBlock()));
        }
        finally
        {
            if (node.getFinallyBlock() != null)
            {
                finish(node.getFinallyBlock());
            }
        }
        return ScriptValue.NULL;
    }

    private void finish(ScriptAST block)
    {
        Flow pending = flow;
        ScriptValue result = returned;
        flow = Flow.NEXT;
        evaluate(block);
        if (flow == Flow.NEXT)
        {
            flow = pending;
            returned = result;
        }
    }

    @Override
    public ScriptValue visitThrow(ScriptAST.ThrowStmt node)
    {
        ScriptValue value = evaluate(node.getExpression());
        throw new ScriptException(value.asString(), node.getLine(), value, null);
    }

    @RequiredArgsConstructor
    private static final class Place
    {
        private final Supplier<ScriptValue> read;
        private final Consumer<ScriptValue> write;
    }
}
