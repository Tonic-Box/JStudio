package com.tonic.script.engine;

import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A node of a parsed script. */
@Getter
public abstract class ScriptAST
{

    private int line;

    /**
     * Notes where the node stands in the script.
     *
     * @param <T> the node's type
     * @param node the node
     * @param line the 1-based line
     * @return the node
     */
    static <T extends ScriptAST> T at(T node, int line)
    {
        ((ScriptAST) node).line = line;
        return node;
    }

    /**
     * Hands the node to the visitor's method for its type.
     *
     * @param <T> the result type
     * @param visitor the visitor
     * @return the visitor's result
     */
    public abstract <T> T accept(Visitor<T> visitor);

    /** The work done for each type of node. */
    public interface Visitor<T>
    {
        T visitLiteral(LiteralExpr node);

        T visitIdentifier(IdentifierExpr node);

        T visitArrayLiteral(ArrayLiteralExpr node);

        T visitObjectLiteral(ObjectLiteralExpr node);

        T visitBinary(BinaryExpr node);

        T visitUnary(UnaryExpr node);

        T visitCall(CallExpr node);

        T visitMemberAccess(MemberAccessExpr node);

        T visitIndex(IndexExpr node);

        T visitArrowFunction(ArrowFunctionExpr node);

        T visitTernary(TernaryExpr node);

        T visitAssignment(AssignmentExpr node);

        T visitUpdate(UpdateExpr node);

        T visitExpressionStmt(ExpressionStmt node);

        T visitVarDecl(VarDeclStmt node);

        T visitIf(IfStmt node);

        T visitReturn(ReturnStmt node);

        T visitBlock(BlockStmt node);

        T visitWhile(WhileStmt node);

        T visitDoWhile(DoWhileStmt node);

        T visitFor(ForStmt node);

        T visitForEach(ForEachStmt node);

        T visitBreak(BreakStmt node);

        T visitContinue(ContinueStmt node);

        T visitTry(TryStmt node);

        T visitThrow(ThrowStmt node);
    }

    /** A number, string, boolean or null constant. */
    @Getter
    @RequiredArgsConstructor
    public static final class LiteralExpr extends ScriptAST
    {
        private final Object value;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitLiteral(this);
        }
    }

    /** A variable read by name. */
    @Getter
    @RequiredArgsConstructor
    public static final class IdentifierExpr extends ScriptAST
    {
        private final String name;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitIdentifier(this);
        }
    }

    /** An array written out element by element. */
    @Getter
    @RequiredArgsConstructor
    public static final class ArrayLiteralExpr extends ScriptAST
    {
        private final List<ScriptAST> elements;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitArrayLiteral(this);
        }
    }

    /** An object written out member by member. */
    @Getter
    @RequiredArgsConstructor
    public static final class ObjectLiteralExpr extends ScriptAST
    {
        private final Map<String, ScriptAST> members;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitObjectLiteral(this);
        }
    }

    /** An operation on two operands. */
    @Getter
    @RequiredArgsConstructor
    public static final class BinaryExpr extends ScriptAST
    {
        private final ScriptAST left;
        private final String operator;
        private final ScriptAST right;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitBinary(this);
        }
    }

    /** A negation of one operand. */
    @Getter
    @RequiredArgsConstructor
    public static final class UnaryExpr extends ScriptAST
    {
        private final String operator;
        private final ScriptAST operand;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitUnary(this);
        }
    }

    /** A function call. */
    @Getter
    @RequiredArgsConstructor
    public static final class CallExpr extends ScriptAST
    {
        private final ScriptAST callee;
        private final List<ScriptAST> arguments;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitCall(this);
        }
    }

    /** A member read by its name; the optional form gives null for a null object. */
    @Getter
    @RequiredArgsConstructor
    public static final class MemberAccessExpr extends ScriptAST
    {
        private final ScriptAST object;
        private final String member;
        private final boolean optional;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitMemberAccess(this);
        }
    }

    /** An array element, a character of a string or an object's member, picked by a value. */
    @Getter
    @RequiredArgsConstructor
    public static final class IndexExpr extends ScriptAST
    {
        private final ScriptAST container;
        private final ScriptAST index;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitIndex(this);
        }
    }

    /** A function; its body is a block or a single expression. */
    @Getter
    @RequiredArgsConstructor
    public static final class ArrowFunctionExpr extends ScriptAST
    {
        private final List<String> parameters;
        private final ScriptAST body;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitArrowFunction(this);
        }
    }

    /** A choice between two values. */
    @Getter
    @RequiredArgsConstructor
    public static final class TernaryExpr extends ScriptAST
    {
        private final ScriptAST condition;
        private final ScriptAST thenBranch;
        private final ScriptAST elseBranch;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitTernary(this);
        }
    }

    /** An assignment, plain or combined with an operation. */
    @Getter
    @RequiredArgsConstructor
    public static final class AssignmentExpr extends ScriptAST
    {
        private final ScriptAST target;
        private final String operator;
        private final ScriptAST value;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitAssignment(this);
        }
    }

    /** An increment or decrement. */
    @Getter
    @RequiredArgsConstructor
    public static final class UpdateExpr extends ScriptAST
    {
        private final ScriptAST operand;
        private final String operator;
        private final boolean prefix;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitUpdate(this);
        }
    }

    /** An expression used as a statement. */
    @Getter
    @RequiredArgsConstructor
    public static final class ExpressionStmt extends ScriptAST
    {
        private final ScriptAST expression;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitExpressionStmt(this);
        }
    }

    /** The declaration of a variable or constant; the initializer may be null. */
    @Getter
    @RequiredArgsConstructor
    public static final class VarDeclStmt extends ScriptAST
    {
        private final String name;
        private final ScriptAST initializer;
        private final boolean constant;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitVarDecl(this);
        }
    }

    /** A condition with its branches; the else branch may be null. */
    @Getter
    @RequiredArgsConstructor
    public static final class IfStmt extends ScriptAST
    {
        private final ScriptAST condition;
        private final ScriptAST thenBranch;
        private final ScriptAST elseBranch;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitIf(this);
        }
    }

    /** The end of a function; the value may be null. */
    @Getter
    @RequiredArgsConstructor
    public static final class ReturnStmt extends ScriptAST
    {
        private final ScriptAST value;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitReturn(this);
        }
    }

    /** Statements with a scope of their own. */
    @Getter
    @RequiredArgsConstructor
    public static final class BlockStmt extends ScriptAST
    {
        private final List<ScriptAST> statements;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitBlock(this);
        }
    }

    /** A loop that tests before every round. */
    @Getter
    @RequiredArgsConstructor
    public static final class WhileStmt extends ScriptAST
    {
        private final ScriptAST condition;
        private final ScriptAST body;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitWhile(this);
        }
    }

    /** A loop that tests after every round. */
    @Getter
    @RequiredArgsConstructor
    public static final class DoWhileStmt extends ScriptAST
    {
        private final ScriptAST body;
        private final ScriptAST condition;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitDoWhile(this);
        }
    }

    /** A counting loop; every part of its head may be null. */
    @Getter
    @RequiredArgsConstructor
    public static final class ForStmt extends ScriptAST
    {
        private final ScriptAST init;
        private final ScriptAST condition;
        private final ScriptAST update;
        private final ScriptAST body;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitFor(this);
        }
    }

    /** A loop over the elements of a value, or over its keys. */
    @Getter
    @RequiredArgsConstructor
    public static final class ForEachStmt extends ScriptAST
    {
        private final String variable;
        private final boolean constant;
        private final ScriptAST iterable;
        private final boolean overKeys;
        private final ScriptAST body;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitForEach(this);
        }
    }

    /** The end of a loop. */
    @Getter
    @RequiredArgsConstructor
    public static final class BreakStmt extends ScriptAST
    {

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitBreak(this);
        }
    }

    /** The end of a loop's round. */
    @Getter
    @RequiredArgsConstructor
    public static final class ContinueStmt extends ScriptAST
    {

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitContinue(this);
        }
    }

    /** A guarded block; the catch parts or the finally block may be null. */
    @Getter
    @RequiredArgsConstructor
    public static final class TryStmt extends ScriptAST
    {
        private final ScriptAST tryBlock;
        private final String catchParameter;
        private final ScriptAST catchBlock;
        private final ScriptAST finallyBlock;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitTry(this);
        }
    }

    /** A failure raised by the script. */
    @Getter
    @RequiredArgsConstructor
    public static final class ThrowStmt extends ScriptAST
    {
        private final ScriptAST expression;

        @Override
        public <T> T accept(Visitor<T> visitor)
        {
            return visitor.visitThrow(this);
        }
    }
}
