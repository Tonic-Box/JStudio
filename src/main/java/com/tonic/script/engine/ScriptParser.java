package com.tonic.script.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Parses the script language. */
public final class ScriptParser
{

    private final List<ScriptToken> tokens;
    private int current;

    private ScriptParser(List<ScriptToken> tokens)
    {
        this.tokens = tokens;
    }

    /**
     * Parses a script.
     *
     * @param source the script
     * @return its statements
     * @throws ScriptSyntaxException if it cannot be read
     */
    public static List<ScriptAST> parse(String source) throws ScriptSyntaxException
    {
        ScriptLexer lexer = new ScriptLexer(source);
        List<ScriptToken> tokens = lexer.tokenize();
        if (!lexer.getErrors().isEmpty())
        {
            throw new ScriptSyntaxException(lexer.getErrors());
        }

        try
        {
            return new ScriptParser(tokens).statements(ScriptToken.Type.EOF);
        }
        catch (SyntaxError e)
        {
            throw new ScriptSyntaxException(List.of(e.getMessage()));
        }
    }

    private List<ScriptAST> statements(ScriptToken.Type end)
    {
        List<ScriptAST> statements = new ArrayList<>();
        while (!check(end) && !check(ScriptToken.Type.EOF))
        {
            statements.add(statement());
        }
        return statements;
    }

    private ScriptAST statement()
    {
        int line = peek().getLine();
        return ScriptAST.at(statementHere(), line);
    }

    private ScriptAST statementHere()
    {
        switch (peek().getType())
        {
            case LET:
            case CONST:
                return ended(declaration());
            case FUNCTION:
                return isNamedFunction() ? namedFunction() : ended(new ScriptAST.ExpressionStmt(expression()));
            case LBRACE:
                return block();
            case IF:
                return ifStatement();
            case WHILE:
                return whileLoop();
            case DO:
                return doWhileLoop();
            case FOR:
                return forLoop();
            case TRY:
                return tryStatement();
            case RETURN:
                advance();
                return ended(new ScriptAST.ReturnStmt(endsStatement() ? null : expression()));
            case BREAK:
                advance();
                return ended(new ScriptAST.BreakStmt());
            case CONTINUE:
                advance();
                return ended(new ScriptAST.ContinueStmt());
            case THROW:
                advance();
                return ended(new ScriptAST.ThrowStmt(expression()));
            default:
                return ended(new ScriptAST.ExpressionStmt(expression()));
        }
    }

    private ScriptAST ended(ScriptAST statement)
    {
        match(ScriptToken.Type.SEMICOLON);
        return statement;
    }

    private boolean endsStatement()
    {
        return check(ScriptToken.Type.SEMICOLON) || check(ScriptToken.Type.RBRACE) || check(ScriptToken.Type.EOF);
    }

    private ScriptAST.VarDeclStmt declaration()
    {
        boolean constant = advance().is(ScriptToken.Type.CONST);
        String name = consume(ScriptToken.Type.IDENTIFIER, "a variable name").getValue();
        return new ScriptAST.VarDeclStmt(name, match(ScriptToken.Type.EQUALS) ? expression() : null, constant);
    }

    private boolean isNamedFunction()
    {
        return tokens.get(current + 1).is(ScriptToken.Type.IDENTIFIER);
    }

    private ScriptAST namedFunction()
    {
        advance();
        String name = advance().getValue();
        return new ScriptAST.VarDeclStmt(name, new ScriptAST.ArrowFunctionExpr(parameters(), block()), true);
    }

    private ScriptAST block()
    {
        consume(ScriptToken.Type.LBRACE, "'{'");
        List<ScriptAST> statements = statements(ScriptToken.Type.RBRACE);
        consume(ScriptToken.Type.RBRACE, "'}'");
        return new ScriptAST.BlockStmt(statements);
    }

    private ScriptAST ifStatement()
    {
        advance();
        ScriptAST condition = parenthesized();
        ScriptAST thenBranch = statement();
        return new ScriptAST.IfStmt(condition, thenBranch, match(ScriptToken.Type.ELSE) ? statement() : null);
    }

    private ScriptAST parenthesized()
    {
        consume(ScriptToken.Type.LPAREN, "'('");
        ScriptAST expression = expression();
        consume(ScriptToken.Type.RPAREN, "')'");
        return expression;
    }

    private ScriptAST whileLoop()
    {
        advance();
        ScriptAST condition = parenthesized();
        return new ScriptAST.WhileStmt(condition, statement());
    }

    private ScriptAST doWhileLoop()
    {
        advance();
        ScriptAST body = statement();
        consume(ScriptToken.Type.WHILE, "'while' after the loop's body");
        return ended(new ScriptAST.DoWhileStmt(body, parenthesized()));
    }

    private ScriptAST forLoop()
    {
        advance();
        consume(ScriptToken.Type.LPAREN, "'('");
        ScriptAST init = null;
        if (check(ScriptToken.Type.LET) || check(ScriptToken.Type.CONST))
        {
            ScriptAST.VarDeclStmt variable = declaration();
            if (variable.getInitializer() == null && (check(ScriptToken.Type.OF) || check(ScriptToken.Type.IN)))
            {
                return forEachLoop(variable);
            }
            init = variable;
        }
        else if (!check(ScriptToken.Type.SEMICOLON))
        {
            init = new ScriptAST.ExpressionStmt(expression());
        }

        consume(ScriptToken.Type.SEMICOLON, "';' after the loop's start");
        ScriptAST condition = check(ScriptToken.Type.SEMICOLON) ? null : expression();
        consume(ScriptToken.Type.SEMICOLON, "';' after the loop's condition");
        ScriptAST update = check(ScriptToken.Type.RPAREN) ? null : expression();
        consume(ScriptToken.Type.RPAREN, "')'");
        return new ScriptAST.ForStmt(init, condition, update, statement());
    }

    private ScriptAST forEachLoop(ScriptAST.VarDeclStmt variable)
    {
        boolean overKeys = advance().is(ScriptToken.Type.IN);
        ScriptAST iterable = expression();
        consume(ScriptToken.Type.RPAREN, "')'");
        return new ScriptAST.ForEachStmt(variable.getName(), variable.isConstant(), iterable, overKeys, statement());
    }

    private ScriptAST tryStatement()
    {
        advance();
        ScriptAST tryBlock = block();
        String parameter = null;
        ScriptAST catchBlock = null;
        if (match(ScriptToken.Type.CATCH))
        {
            if (match(ScriptToken.Type.LPAREN))
            {
                parameter = consume(ScriptToken.Type.IDENTIFIER, "a name for the failure").getValue();
                consume(ScriptToken.Type.RPAREN, "')'");
            }
            catchBlock = block();
        }

        ScriptAST finallyBlock = match(ScriptToken.Type.FINALLY) ? block() : null;
        if (catchBlock == null && finallyBlock == null)
        {
            throw expected("'catch' or 'finally' after a try block");
        }
        return new ScriptAST.TryStmt(tryBlock, parameter, catchBlock, finallyBlock);
    }

    private ScriptAST expression()
    {
        int line = peek().getLine();
        ScriptAST target = ternary();
        if (!match(ScriptToken.Type.EQUALS, ScriptToken.Type.PLUS_EQUALS, ScriptToken.Type.MINUS_EQUALS, ScriptToken.Type.STAR_EQUALS, ScriptToken.Type.SLASH_EQUALS))
        {
            return target;
        }

        String operator = previous().getValue();
        requireAssignable(target);
        return ScriptAST.at(new ScriptAST.AssignmentExpr(target, operator, expression()), line);
    }

    private void requireAssignable(ScriptAST target)
    {
        boolean optional = target instanceof ScriptAST.MemberAccessExpr && ((ScriptAST.MemberAccessExpr) target).isOptional();
        if (optional || !(target instanceof ScriptAST.IdentifierExpr || target instanceof ScriptAST.MemberAccessExpr || target instanceof ScriptAST.IndexExpr))
        {
            throw new SyntaxError("Line " + previous().getLine() + ": only a variable, a member or an array element can be assigned");
        }
    }

    private ScriptAST ternary()
    {
        ScriptAST condition = or();
        if (!match(ScriptToken.Type.QUESTION))
        {
            return condition;
        }

        ScriptAST thenBranch = expression();
        consume(ScriptToken.Type.COLON, "':'");
        return new ScriptAST.TernaryExpr(condition, thenBranch, expression());
    }

    private ScriptAST or()
    {
        return leftToRight(this::and, ScriptToken.Type.OR);
    }

    private ScriptAST and()
    {
        return leftToRight(this::equality, ScriptToken.Type.AND);
    }

    private ScriptAST equality()
    {
        return leftToRight(this::comparison, ScriptToken.Type.EQUALS_EQUALS, ScriptToken.Type.NOT_EQUALS);
    }

    private ScriptAST comparison()
    {
        return leftToRight(this::sum, ScriptToken.Type.LESS, ScriptToken.Type.LESS_EQUALS, ScriptToken.Type.GREATER, ScriptToken.Type.GREATER_EQUALS);
    }

    private ScriptAST sum()
    {
        return leftToRight(this::product, ScriptToken.Type.PLUS, ScriptToken.Type.MINUS);
    }

    private ScriptAST product()
    {
        return leftToRight(this::unary, ScriptToken.Type.STAR, ScriptToken.Type.SLASH, ScriptToken.Type.PERCENT);
    }

    private ScriptAST leftToRight(Supplier<ScriptAST> operand, ScriptToken.Type... operators)
    {
        ScriptAST left = operand.get();
        while (match(operators))
        {
            String operator = previous().getValue();
            left = new ScriptAST.BinaryExpr(left, operator, operand.get());
        }
        return left;
    }

    private ScriptAST unary()
    {
        if (match(ScriptToken.Type.NOT, ScriptToken.Type.MINUS))
        {
            return new ScriptAST.UnaryExpr(previous().getValue(), unary());
        }
        if (match(ScriptToken.Type.PLUS_PLUS, ScriptToken.Type.MINUS_MINUS))
        {
            return update(previous(), unary(), true);
        }
        return postfix();
    }

    private ScriptAST update(ScriptToken operator, ScriptAST operand, boolean prefix)
    {
        requireAssignable(operand);
        return ScriptAST.at(new ScriptAST.UpdateExpr(operand, operator.getValue(), prefix), operator.getLine());
    }

    private ScriptAST postfix()
    {
        ScriptAST value = primary();
        while (true)
        {
            ScriptToken operator = peek();
            if (match(ScriptToken.Type.LPAREN))
            {
                value = new ScriptAST.CallExpr(value, elements(ScriptToken.Type.RPAREN, "')'"));
            }
            else if (match(ScriptToken.Type.DOT))
            {
                value = new ScriptAST.MemberAccessExpr(value, memberName(), false);
            }
            else if (check(ScriptToken.Type.QUESTION) && tokens.get(current + 1).is(ScriptToken.Type.DOT))
            {
                advance();
                advance();
                value = new ScriptAST.MemberAccessExpr(value, memberName(), true);
            }
            else if (match(ScriptToken.Type.LBRACKET))
            {
                value = new ScriptAST.IndexExpr(value, expression());
                consume(ScriptToken.Type.RBRACKET, "']'");
            }
            else if (match(ScriptToken.Type.PLUS_PLUS, ScriptToken.Type.MINUS_MINUS))
            {
                value = update(operator, value, false);
            }
            else
            {
                return value;
            }
            ScriptAST.at(value, operator.getLine());
        }
    }

    private String memberName()
    {
        ScriptToken name = peek();
        if (name.is(ScriptToken.Type.IDENTIFIER) || name.isKeyword())
        {
            return advance().getValue();
        }
        throw expected("a member's name");
    }

    private List<ScriptAST> elements(ScriptToken.Type end, String endName)
    {
        List<ScriptAST> elements = new ArrayList<>();
        while (!check(end))
        {
            elements.add(expression());
            if (!match(ScriptToken.Type.COMMA))
            {
                break;
            }
        }
        consume(end, "',' or " + endName);
        return elements;
    }

    private static Number numberOf(String text)
    {
        try
        {
            return Long.valueOf(text);
        }
        catch (NumberFormatException e)
        {
            return Double.valueOf(text);
        }
    }

    private ScriptAST primary()
    {
        ScriptToken token = peek();
        return ScriptAST.at(primaryHere(token), token.getLine());
    }

    private ScriptAST primaryHere(ScriptToken token)
    {
        switch (token.getType())
        {
            case NUMBER:
                return new ScriptAST.LiteralExpr(numberOf(advance().getValue()));
            case STRING:
                return new ScriptAST.LiteralExpr(advance().getValue());
            case TRUE:
            case FALSE:
                return new ScriptAST.LiteralExpr(advance().is(ScriptToken.Type.TRUE));
            case NULL:
                advance();
                return new ScriptAST.LiteralExpr(null);
            case LBRACKET:
                advance();
                return new ScriptAST.ArrayLiteralExpr(elements(ScriptToken.Type.RBRACKET, "']'"));
            case LBRACE:
                return objectLiteral();
            case FUNCTION:
                advance();
                return new ScriptAST.ArrowFunctionExpr(parameters(), block());
            case LPAREN:
                return isArrowFunction() ? arrowFunction(parameters()) : parenthesized();
            case IDENTIFIER:
                String name = advance().getValue();
                return check(ScriptToken.Type.ARROW) ? arrowFunction(List.of(name)) : new ScriptAST.IdentifierExpr(name);
            default:
                throw expected("a value");
        }
    }

    private ScriptAST objectLiteral()
    {
        advance();
        Map<String, ScriptAST> members = new LinkedHashMap<>();
        while (!check(ScriptToken.Type.RBRACE))
        {
            ScriptToken token = peek();
            String name = match(ScriptToken.Type.STRING, ScriptToken.Type.NUMBER) ? token.getValue() : memberName();
            boolean shorthand = token.is(ScriptToken.Type.IDENTIFIER) && !check(ScriptToken.Type.COLON);
            if (!shorthand)
            {
                consume(ScriptToken.Type.COLON, "':'");
            }
            members.put(name, shorthand ? ScriptAST.at(new ScriptAST.IdentifierExpr(name), token.getLine()) : expression());
            if (!match(ScriptToken.Type.COMMA))
            {
                break;
            }
        }
        consume(ScriptToken.Type.RBRACE, "',' or '}'");
        return new ScriptAST.ObjectLiteralExpr(members);
    }

    private boolean isArrowFunction()
    {
        int depth = 0;
        for (int index = current; index < tokens.size(); index++)
        {
            ScriptToken token = tokens.get(index);
            depth += token.is(ScriptToken.Type.LPAREN) ? 1 : token.is(ScriptToken.Type.RPAREN) ? -1 : 0;
            if (depth == 0)
            {
                return tokens.get(index + 1).is(ScriptToken.Type.ARROW);
            }
        }
        return false;
    }

    private List<String> parameters()
    {
        consume(ScriptToken.Type.LPAREN, "'('");
        List<String> parameters = new ArrayList<>();
        while (!check(ScriptToken.Type.RPAREN))
        {
            parameters.add(consume(ScriptToken.Type.IDENTIFIER, "a parameter's name").getValue());
            if (!match(ScriptToken.Type.COMMA))
            {
                break;
            }
        }
        consume(ScriptToken.Type.RPAREN, "',' or ')'");
        return parameters;
    }

    private ScriptAST arrowFunction(List<String> parameters)
    {
        consume(ScriptToken.Type.ARROW, "'=>'");
        return new ScriptAST.ArrowFunctionExpr(parameters, check(ScriptToken.Type.LBRACE) ? block() : expression());
    }

    private boolean match(ScriptToken.Type... types)
    {
        boolean matches = peek().is(types);
        if (matches)
        {
            advance();
        }
        return matches;
    }

    private boolean check(ScriptToken.Type type)
    {
        return peek().is(type);
    }

    private ScriptToken advance()
    {
        ScriptToken token = peek();
        if (!token.is(ScriptToken.Type.EOF))
        {
            current++;
        }
        return token;
    }

    private ScriptToken peek()
    {
        return tokens.get(current);
    }

    private ScriptToken previous()
    {
        return tokens.get(Math.max(0, current - 1));
    }

    private ScriptToken consume(ScriptToken.Type type, String name)
    {
        if (!check(type))
        {
            throw expected(name);
        }
        return advance();
    }

    private SyntaxError expected(String name)
    {
        ScriptToken found = peek();
        return new SyntaxError("Line " + found.getLine() + ": expected " + name + " but found " + (found.is(ScriptToken.Type.EOF) ? "the end of the script" : "'" + found.getValue() + "'"));
    }

    private static final class SyntaxError extends RuntimeException
    {
        private SyntaxError(String message)
        {
            super(message);
        }
    }
}
