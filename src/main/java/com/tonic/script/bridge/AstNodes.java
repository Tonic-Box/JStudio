package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.source.ast.ASTNode;
import com.tonic.yabr.analysis.source.ast.expr.*;
import com.tonic.yabr.analysis.source.ast.stmt.*;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.Getter;

/** Shows the nodes of decompiled code to scripts, and counts what scripts change in the method being worked on. */
final class AstNodes
{

    private static final Map<String, Class<? extends ASTNode>> TYPES = Stream.of(MethodCallExpr.class, BinaryExpr.class, UnaryExpr.class, FieldAccessExpr.class, VarRefExpr.class, LiteralExpr.class, TernaryExpr.class, CastExpr.class, InstanceOfExpr.class, ArrayAccessExpr.class, ArrayInitExpr.class, NewExpr.class, NewArrayExpr.class, ThisExpr.class, LambdaExpr.class, MethodRefExpr.class, ClassExpr.class, SwitchExpr.class, IfStmt.class, WhileStmt.class, DoWhileStmt.class, ForStmt.class, ForEachStmt.class, ReturnStmt.class, BlockStmt.class, ExprStmt.class, VarDeclStmt.class, ThrowStmt.class, TryCatchStmt.class, SwitchStmt.class, SynchronizedStmt.class, LabeledStmt.class, BreakStmt.class, ContinueStmt.class).collect(Collectors.toMap(Class::getSimpleName, Function.identity()));

    private ASTNode edited;
    @Getter
    private int changes;

    /**
     * Starts counting anew.
     *
     * @param body the code whose changes count
     */
    void startOn(ASTNode body)
    {
        edited = body;
        changes = 0;
    }

    /** Counts a change. */
    void countChange()
    {
        changes++;
    }

    private void changing(ASTNode node)
    {
        if (edited != null && node.getRoot() == edited.getRoot())
        {
            countChange();
        }
    }

    /**
     * Shows a node.
     *
     * @param node the node, or null
     * @return what scripts see
     */
    ScriptValue wrap(ASTNode node)
    {
        if (node == null)
        {
            return ScriptValue.NULL;
        }
        ScriptObject object = new ScriptObject(node).value("type", node.getClass().getSimpleName()).lazy("parent", () -> wrap(node.getParent()));
        addSearches(object, node);
        addChanges(object, node);
        if (node instanceof Expression)
        {
            object.lazy("valueType", () -> ((Expression) node).getType() == null ? null : ((Expression) node).getType().toJavaSource());
        }
        addDetails(object, node);
        return ScriptValue.of(object);
    }

    private List<ScriptValue> wrapAll(List<? extends ASTNode> nodes)
    {
        return nodes.stream().map(this::wrap).collect(Collectors.toList());
    }

    private void addSearches(ScriptObject object, ASTNode node)
    {
        object.function("walk", visitor ->
        {
            ScriptFunction visit = visitor.asFunction();
            node.walk(each -> visit.callWith(wrap(each)));
            return null;
        });
        object.function("findFirst", (type, test) -> wrap(node.findFirst(typeOf(type), each -> passes(test, each)).orElse(null)));
        object.function("findAll", (type, test) -> wrapAll(node.findAll(typeOf(type), each -> passes(test, each))));
        object.function("findAncestor", type -> wrap(node.findAncestor(typeOf(type)).orElse(null)));
        object.function("getChildren", () -> wrapAll(node.getChildren()));
    }

    private boolean passes(ScriptValue test, ASTNode node)
    {
        return test.isNull() || test.asFunction().callWith(wrap(node)).asBoolean();
    }

    @SuppressWarnings("unchecked")
    private static Class<ASTNode> typeOf(ScriptValue name)
    {
        if (name.isFunction())
        {
            throw new ScriptException("Name the type of node to look for before the test, for example \"MethodCallExpr\"");
        }
        Class<? extends ASTNode> type = TYPES.get(name.asString());
        if (type == null)
        {
            throw new ScriptException("There is no type of node called '" + name.asString() + "'");
        }
        return (Class<ASTNode>) type;
    }

    private void addChanges(ScriptObject object, ASTNode node)
    {
        object.function("clone", () -> wrap(node.deepClone()));
        object.function("replaceWith", replacement ->
        {
            ASTNode added = detached(node instanceof Statement ? statement(replacement) : expression(replacement));
            changing(node);
            return node.replaceWith(added);
        });
        object.function("remove", () ->
        {
            changing(node);
            return node.remove();
        });
    }

    private void addDetails(ScriptObject object, ASTNode node)
    {
        if (node instanceof MethodCallExpr)
        {
            MethodCallExpr call = (MethodCallExpr) node;
            object.value("name", call.getMethodName()).value("owner", call.getOwnerClass()).value("descriptor", call.getDescriptor()).value("isStatic", call.isStatic());
            object.lazy("receiver", () -> wrap(call.getReceiver())).lazy("args", () -> wrapAll(call.getArguments()));
        }
        else if (node instanceof FieldAccessExpr)
        {
            FieldAccessExpr field = (FieldAccessExpr) node;
            object.value("name", field.getFieldName()).value("owner", field.getOwnerClass()).value("isStatic", field.isStatic()).lazy("receiver", () -> wrap(field.getReceiver()));
        }
        else if (node instanceof NewExpr)
        {
            object.value("className", ((NewExpr) node).getClassName()).lazy("args", () -> wrapAll(((NewExpr) node).getArguments()));
        }
        else if (node instanceof BinaryExpr)
        {
            addDetails(object, (BinaryExpr) node);
        }
        else if (node instanceof UnaryExpr)
        {
            UnaryExpr unary = (UnaryExpr) node;
            object.value("op", unary.getOperator().getSymbol()).value("isPrefix", unary.isPrefix());
            part(object, unary, "operand", unary.getOperand(), this::expression, UnaryExpr::withOperand);
        }
        else if (node instanceof LiteralExpr)
        {
            LiteralExpr literal = (LiteralExpr) node;
            object.value("value", literal.getValue()).value("isNull", literal.isNull()).value("isString", literal.isString()).value("isNumeric", literal.isNumeric()).value("isConstant", true);
        }
        else if (node instanceof VarRefExpr)
        {
            object.value("name", ((VarRefExpr) node).getName());
        }
        else if (node instanceof TernaryExpr)
        {
            TernaryExpr ternary = (TernaryExpr) node;
            part(object, ternary, "condition", ternary.getCondition(), this::expression, TernaryExpr::withCondition);
            part(object, ternary, "thenExpr", ternary.getThenExpr(), this::expression, TernaryExpr::withThenExpr);
            part(object, ternary, "elseExpr", ternary.getElseExpr(), this::expression, TernaryExpr::withElseExpr);
        }
        else if (node instanceof IfStmt)
        {
            IfStmt choice = (IfStmt) node;
            part(object, choice, "condition", choice.getCondition(), this::expression, IfStmt::withCondition);
            part(object, choice, "thenBranch", choice.getThenBranch(), this::statement, IfStmt::withThenBranch);
            part(object, choice, "elseBranch", choice.getElseBranch(), this::statement, IfStmt::withElseBranch);
        }
        else if (node instanceof WhileStmt)
        {
            WhileStmt loop = (WhileStmt) node;
            part(object, loop, "condition", loop.getCondition(), this::expression, WhileStmt::withCondition);
            part(object, loop, "body", loop.getBody(), this::statement, WhileStmt::withBody);
        }
        else if (node instanceof ReturnStmt)
        {
            part(object, (ReturnStmt) node, "value", ((ReturnStmt) node).getValue(), this::expression, ReturnStmt::withValue);
        }
        else if (node instanceof BlockStmt)
        {
            object.lazy("statements", () -> wrapAll(((BlockStmt) node).getStatements()));
        }
        else if (node instanceof ExprStmt)
        {
            object.lazy("expression", () -> wrap(((ExprStmt) node).getExpression()));
        }
    }

    private void addDetails(ScriptObject object, BinaryExpr binary)
    {
        object.value("op", binary.getOperator().getSymbol()).value("isComparison", binary.isComparison()).value("isLogical", binary.isLogical()).value("isAssignment", binary.isAssignment());
        part(object, binary, "left", binary.getLeft(), this::expression, BinaryExpr::withLeft);
        part(object, binary, "right", binary.getRight(), this::expression, BinaryExpr::withRight);
    }

    private <T extends ASTNode, C extends ASTNode> void part(ScriptObject object, T node, String name, C current, Function<ScriptValue, C> read, BiFunction<T, C, ? extends ASTNode> write)
    {
        object.lazy(name, () -> wrap(current));
        object.function("with" + Character.toUpperCase(name.charAt(0)) + name.substring(1), value ->
        {
            C added = detached(read.apply(value));
            changing(node);
            return wrap(write.apply(node, added));
        });
    }

    /**
     * Gives an expression a script hands over.
     *
     * @param value a node, or a plain value to make a literal of
     * @return the expression
     * @throws ScriptException if the value is neither
     */
    Expression expression(ScriptValue value)
    {
        Expression expression = value.asJava(Expression.class);
        return expression != null ? expression : literal(value);
    }

    private static Expression literal(ScriptValue value)
    {
        switch (value.getType())
        {
            case NULL:
                return LiteralExpr.ofNull();
            case BOOLEAN:
                return LiteralExpr.ofBoolean(value.asBoolean());
            case STRING:
                return LiteralExpr.ofString(value.asString());
            case NUMBER:
                Number number = value.asExactNumber();
                return number instanceof Integer ? LiteralExpr.ofInt((Integer) number) : number instanceof Long ? LiteralExpr.ofLong((Long) number) : LiteralExpr.ofDouble((Double) number);
            default:
                throw new ScriptException("Expected an expression, but got " + value.describe());
        }
    }

    /**
     * Gives a statement a script hands over.
     *
     * @param value a node; an expression becomes a statement
     * @return the statement, or null for the null value
     * @throws ScriptException if the value is no node
     */
    Statement statement(ScriptValue value)
    {
        if (value.isNull())
        {
            return null;
        }
        Statement statement = value.asJava(Statement.class);
        if (statement == null && value.asJava(Expression.class) == null)
        {
            throw new ScriptException("Expected a statement, but got " + value.describe());
        }
        return statement != null ? statement : new ExprStmt(detached(value.asJava(Expression.class)));
    }

    /**
     * Gives a node that can be put into the code: one that already stands somewhere is copied.
     *
     * @param <T> the node's type
     * @param node the node, or null
     * @return the node or its copy
     */
    @SuppressWarnings("unchecked")
    <T extends ASTNode> T detached(T node)
    {
        return node == null || node.getParent() == null ? node : (T) node.deepClone();
    }
}
