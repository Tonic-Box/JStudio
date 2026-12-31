package com.tonic.script.bridge;

import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptFunction;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import com.tonic.yabr.analysis.source.ast.ASTNode;
import com.tonic.yabr.analysis.source.ast.expr.Expression;
import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.ast.type.SourceType;
import com.tonic.yabr.analysis.source.ast.type.TypeUtils;
import com.tonic.yabr.analysis.source.ast.validation.ASTValidator;
import com.tonic.yabr.analysis.source.editor.ASTEditor;
import com.tonic.yabr.analysis.source.editor.Replacement;
import com.tonic.yabr.analysis.source.lower.TypeResolver;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Lets scripts change methods as decompiled Java. */
public final class ASTBridge extends AbstractHandlerBridge
{

    private final AstNodes nodes = new AstNodes();
    private final AstFactory factory;

    /**
     * Creates the bridge.
     *
     * @param target the class and method being worked on, handed to every handler
     * @param types looks up the members of classes as the class being worked on sees them
     */
    public ASTBridge(ScriptValue target, Supplier<TypeResolver> types)
    {
        super("ast", target);
        this.factory = new AstFactory(nodes, types);
    }

    @Override
    protected void addMembers(ScriptObject object)
    {
        addEvents(object, "onMethodCall", "onFieldAccess", "onBinaryExpr", "onUnaryExpr", "onIf", "onReturn");
        object.value("factory", factory.createObject());
        object.function("validate", ASTBridge::validate);
        addTypeTest(object, "isNumeric", TypeUtils::isNumeric);
        addTypeTest(object, "isIntegral", TypeUtils::isIntegral);
        addTypeTest(object, "isPrimitive", TypeUtils::isPrimitive);
        addTypeTest(object, "isReference", TypeUtils::isReference);
        addTypeTest(object, "isVoid", TypeUtils::isVoid);
        addTypeTest(object, "isBoxedType", TypeUtils::isBoxedType);
        addTypeChange(object, "box", TypeUtils::box);
        addTypeChange(object, "unbox", TypeUtils::unbox);
        object.function("getSimpleName", type -> TypeUtils.getSimpleName(factory.type(type)));
    }

    private void addTypeTest(ScriptObject object, String name, Predicate<SourceType> test)
    {
        object.function(name, type -> test.test(factory.type(type)));
    }

    private void addTypeChange(ScriptObject object, String name, Function<SourceType, SourceType> change)
    {
        object.function(name, type ->
        {
            SourceType changed = change.apply(factory.type(type));
            return changed == null ? null : changed.toJavaSource();
        });
    }

    private static ScriptObject validate(ScriptValue value)
    {
        ASTNode node = value.asJava(ASTNode.class);
        if (node == null)
        {
            throw new ScriptException("Expected a node, but got " + value.describe());
        }

        ASTValidator.ValidationResult result = new ASTValidator().validate(node);
        List<ScriptObject> errors = result.getErrors().stream().map(error -> new ScriptObject().value("category", error.getCategory().name()).value("severity", error.getSeverity().name()).value("message", error.getMessage())).collect(Collectors.toList());
        return new ScriptObject().value("valid", result.isValid()).value("errors", errors);
    }

    /**
     * Calls the handlers for what a method's code contains and changes the code as they ask.
     *
     * @param body the code
     * @param name the method's name
     * @param descriptor its descriptor
     * @param owner the internal name of its class
     * @return how many changes were made
     */
    public int applyTo(BlockStmt body, String name, String descriptor, String owner)
    {
        nodes.startOn(body);
        ASTEditor editor = new ASTEditor(body, name, descriptor, owner);
        handlersOf("onMethodCall").forEach(handler -> editor.onMethodCall((context, node) -> edited(handler, node)));
        handlersOf("onFieldAccess").forEach(handler -> editor.onFieldAccess((context, node) -> edited(handler, node)));
        handlersOf("onBinaryExpr").forEach(handler -> editor.onBinaryExpr((context, node) -> edited(handler, node)));
        handlersOf("onUnaryExpr").forEach(handler -> editor.onUnaryExpr((context, node) -> edited(handler, node)));
        handlersOf("onIf").forEach(handler -> editor.onIf((context, node) -> edited(handler, node)));
        handlersOf("onReturn").forEach(handler -> editor.onReturn((context, node) -> edited(handler, node)));
        editor.apply();
        return nodes.getChanges();
    }

    private Replacement edited(ScriptFunction handler, ASTNode node)
    {
        ScriptValue result = call(handler, nodes.wrap(node));
        if (isRemoval(result))
        {
            nodes.countChange();
            return Replacement.remove();
        }

        ASTNode replacement = result.asJava(ASTNode.class);
        if (replacement == null || replacement == node)
        {
            return Replacement.keep();
        }
        nodes.countChange();
        return node instanceof Expression ? Replacement.with(nodes.detached(nodes.expression(result))) : Replacement.with(nodes.detached(nodes.statement(result)));
    }
}
