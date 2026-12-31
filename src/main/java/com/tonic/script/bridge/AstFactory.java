package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.source.ast.ASTNode;
import com.tonic.yabr.analysis.source.ast.expr.BinaryOperator;
import com.tonic.yabr.analysis.source.ast.expr.Expression;
import com.tonic.yabr.analysis.source.ast.expr.UnaryOperator;
import com.tonic.yabr.analysis.source.ast.stmt.BreakStmt;
import com.tonic.yabr.analysis.source.ast.stmt.ContinueStmt;
import com.tonic.yabr.analysis.source.ast.stmt.Statement;
import com.tonic.yabr.analysis.source.ast.stmt.WhileStmt;
import com.tonic.yabr.analysis.source.ast.type.PrimitiveSourceType;
import com.tonic.yabr.analysis.source.ast.type.SourceType;
import com.tonic.yabr.analysis.source.editor.util.ASTFactory;
import com.tonic.yabr.analysis.source.lower.TypeResolver;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

/** Makes new code for scripts. The types of calls and field reads are looked up in the project and its libraries. */
@RequiredArgsConstructor
final class AstFactory
{

    private final ASTFactory factory = new ASTFactory();
    private final AstNodes nodes;
    private final Supplier<TypeResolver> types;

    /**
     * Makes the object scripts see.
     *
     * @return the object
     */
    ScriptObject createObject()
    {
        ScriptObject object = new ScriptObject(this);
        addLiterals(object);
        addOperations(object);
        addMembers(object);
        addStatements(object);
        return object;
    }

    private void addLiterals(ScriptObject object)
    {
        for (String name : List.of("intLit", "intLiteral"))
        {
            object.function(name, value -> wrap(factory.intLiteral(value.asInt())));
        }
        for (String name : List.of("boolLit", "boolLiteral"))
        {
            object.function(name, value -> wrap(factory.boolLiteral(value.asBoolean())));
        }
        for (String name : List.of("stringLit", "stringLiteral"))
        {
            object.function(name, value -> wrap(factory.stringLiteral(value.asString())));
        }
        for (String name : List.of("nullLit", "nullLiteral"))
        {
            object.function(name, () -> wrap(factory.nullLiteral()));
        }
        object.function("longLit", value -> wrap(factory.longLiteral(value.asLong())));
        object.function("floatLit", value -> wrap(factory.floatLiteral((float) value.asNumber())));
        object.function("doubleLit", value -> wrap(factory.doubleLiteral(value.asNumber())));
        object.function("varRef", (name, type) -> wrap(factory.variable(name.asString(), type(type))));
        object.function("intVar", name -> wrap(factory.variable(name.asString(), PrimitiveSourceType.INT)));
        object.function("boolVar", name -> wrap(factory.variable(name.asString(), PrimitiveSourceType.BOOLEAN)));
    }

    private void addOperations(ScriptObject object)
    {
        addBinary(object, "add", BinaryOperator.ADD);
        addBinary(object, "sub", BinaryOperator.SUB);
        addBinary(object, "mul", BinaryOperator.MUL);
        addBinary(object, "div", BinaryOperator.DIV);
        addBinary(object, "mod", BinaryOperator.MOD);
        addBinary(object, "eq", BinaryOperator.EQ);
        addBinary(object, "ne", BinaryOperator.NE);
        addBinary(object, "lt", BinaryOperator.LT);
        addBinary(object, "le", BinaryOperator.LE);
        addBinary(object, "gt", BinaryOperator.GT);
        addBinary(object, "ge", BinaryOperator.GE);
        addBinary(object, "and", BinaryOperator.AND);
        addBinary(object, "or", BinaryOperator.OR);
        addBinary(object, "assign", BinaryOperator.ASSIGN);
        addUnary(object, "neg", UnaryOperator.NEG);
        addUnary(object, "preIncr", UnaryOperator.PRE_INC);
        addUnary(object, "postIncr", UnaryOperator.POST_INC);
        addUnary(object, "preDecr", UnaryOperator.PRE_DEC);
        addUnary(object, "postDecr", UnaryOperator.POST_DEC);
        object.function("not", operand -> wrap(factory.not(expression(operand))));
        object.variadic("binary", parts -> binary(operator(part(parts, 1, "binary").asString()), parts.get(0), part(parts, 2, "binary")));
        object.variadic("ternary", parts ->
        {
            Expression otherwise = expression(part(parts, 2, "ternary"));
            Expression then = expression(parts.get(1));
            return wrap(factory.ternary(expression(parts.get(0)), then, otherwise, then.getType()));
        });
    }

    private void addBinary(ScriptObject object, String name, BinaryOperator operator)
    {
        object.function(name, (left, right) -> binary(operator, left, right));
    }

    private ScriptValue binary(BinaryOperator operator, ScriptValue left, ScriptValue right)
    {
        Expression first = expression(left);
        boolean test = operator.isComparison() || operator.isLogical();
        return wrap(factory.binary(first, operator, expression(right), test ? PrimitiveSourceType.BOOLEAN : first.getType()));
    }

    private static BinaryOperator operator(String symbol)
    {
        return Arrays.stream(BinaryOperator.values()).filter(operator -> operator.getSymbol().equals(symbol)).findFirst().orElseThrow(() -> new ScriptException("There is no operator " + symbol));
    }

    private void addUnary(ScriptObject object, String name, UnaryOperator operator)
    {
        object.function(name, value ->
        {
            Expression operand = expression(value);
            return wrap(factory.unary(operator, operand, operand.getType()));
        });
    }

    private void addMembers(ScriptObject object)
    {
        object.variadic("methodCall", parts ->
        {
            String name = part(parts, 1, "methodCall").asString();
            Expression receiver = expression(parts.get(0));
            Expression[] arguments = arguments(parts);
            String owner = ownerOf(receiver);
            return wrap(factory.instanceCall(receiver, owner, name, returnType(owner, name, arguments), arguments));
        });
        object.variadic("staticCall", parts ->
        {
            String name = part(parts, 1, "staticCall").asString();
            String owner = types.get().resolveInternalName(parts.get(0).asString().replace('.', '/'));
            Expression[] arguments = arguments(parts);
            return wrap(factory.staticCall(owner, name, returnType(owner, name, arguments), arguments));
        });
        object.function("fieldAccess", (value, name) ->
        {
            Expression receiver = expression(value);
            String owner = ownerOf(receiver);
            return wrap(factory.fieldAccess(receiver, name.asString(), owner, fieldType(owner, name.asString())));
        });
        object.function("staticField", (className, name) ->
        {
            String owner = types.get().resolveInternalName(className.asString().replace('.', '/'));
            return wrap(factory.staticField(owner, name.asString(), fieldType(owner, name.asString())));
        });
    }

    private Expression[] arguments(List<ScriptValue> parts)
    {
        return parts.stream().skip(2).map(this::expression).toArray(Expression[]::new);
    }

    private static String ownerOf(Expression receiver)
    {
        String descriptor = receiver.getType().toIRType().getDescriptor();
        if (descriptor.length() == 1)
        {
            throw new ScriptException("A value of type " + receiver.getType().toJavaSource() + " has no members");
        }
        return descriptor.startsWith("[") ? "java/lang/Object" : descriptor.substring(1, descriptor.length() - 1);
    }

    private SourceType returnType(String owner, String name, Expression[] arguments)
    {
        SourceType type = types.get().resolveMethodReturnType(owner, name, Arrays.stream(arguments).map(Expression::getType).collect(Collectors.toList()));
        if (type == null)
        {
            throw new ScriptException("The class " + owner + " has no method " + name + " that takes these " + arguments.length + " arguments");
        }
        return type;
    }

    private SourceType fieldType(String owner, String name)
    {
        SourceType type = types.get().resolveFieldType(owner, name);
        if (type == null)
        {
            throw new ScriptException("The class " + owner + " has no field " + name);
        }
        return type;
    }

    private void addStatements(ScriptObject object)
    {
        object.variadic("block", parts -> wrap(factory.block(parts.stream().map(this::statement).collect(Collectors.toList()))));
        object.function("ifStmt", (condition, then) -> wrap(factory.ifStmt(expression(condition), statement(then))));
        object.variadic("ifElse", parts -> wrap(factory.ifElseStmt(expression(parts.get(0)), statement(part(parts, 1, "ifElse")), statement(part(parts, 2, "ifElse")))));
        object.function("whileLoop", (condition, body) -> wrap(new WhileStmt(expression(condition), statement(body))));
        object.function("returnStmt", value -> wrap(factory.returnStmt(expression(value))));
        object.function("returnVoid", () -> wrap(factory.returnVoid()));
        object.function("throwStmt", exception -> wrap(factory.throwStmt(expression(exception))));
        object.function("breakStmt", () -> wrap(new BreakStmt()));
        object.function("continueStmt", () -> wrap(new ContinueStmt()));
        object.function("exprStmt", value -> wrap(factory.exprStmt(expression(value))));
    }

    private static ScriptValue part(List<ScriptValue> parts, int index, String function)
    {
        if (index >= parts.size())
        {
            throw new ScriptException(function + " needs at least " + (index + 1) + " arguments");
        }
        return parts.get(index);
    }

    /**
     * Reads a type a script names.
     *
     * @param name the name, as in Java source, with dots or slashes between packages; the null value means Object
     * @return the type
     */
    SourceType type(ScriptValue name)
    {
        return factory.parseType(name.isNull() ? null : name.asString());
    }

    private Expression expression(ScriptValue value)
    {
        return nodes.detached(nodes.expression(value));
    }

    private Statement statement(ScriptValue value)
    {
        return nodes.detached(nodes.statement(value));
    }

    private ScriptValue wrap(ASTNode node)
    {
        return nodes.wrap(node);
    }

    @Override
    public String toString()
    {
        return "[ast.factory]";
    }
}
