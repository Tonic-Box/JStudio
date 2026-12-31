package com.tonic.ui.theme;

import java.awt.Color;

/** The colors of code. A color given to a component once follows a change of the theme. */
public final class SyntaxColors
{

    private static final Color JAVA_KEYWORD = new ThemeColor(Theme::getJavaKeyword);
    private static final Color JAVA_TYPE = new ThemeColor(Theme::getJavaType);
    private static final Color JAVA_STRING = new ThemeColor(Theme::getJavaString);
    private static final Color JAVA_NUMBER = new ThemeColor(Theme::getJavaNumber);
    private static final Color JAVA_COMMENT = new ThemeColor(Theme::getJavaComment);
    private static final Color JAVA_METHOD = new ThemeColor(Theme::getJavaMethod);
    private static final Color JAVA_ANNOTATION = new ThemeColor(Theme::getJavaAnnotation);
    private static final Color JAVA_OPERATOR = new ThemeColor(Theme::getJavaOperator);
    private static final Color JAVA_CONSTANT = new ThemeColor(Theme::getJavaConstant);
    private static final Color BC_LOAD = new ThemeColor(Theme::getBcLoad);
    private static final Color BC_STORE = new ThemeColor(Theme::getBcStore);
    private static final Color BC_INVOKE = new ThemeColor(Theme::getBcInvoke);
    private static final Color BC_FIELD = new ThemeColor(Theme::getBcField);
    private static final Color BC_BRANCH = new ThemeColor(Theme::getBcBranch);
    private static final Color BC_STACK = new ThemeColor(Theme::getBcStack);
    private static final Color BC_CONST = new ThemeColor(Theme::getBcConst);
    private static final Color BC_RETURN = new ThemeColor(Theme::getBcReturn);
    private static final Color BC_NEW = new ThemeColor(Theme::getBcNew);
    private static final Color BC_ARITHMETIC = new ThemeColor(Theme::getBcArithmetic);
    private static final Color BC_TYPE = new ThemeColor(Theme::getBcType);
    private static final Color BC_OFFSET = new ThemeColor(Theme::getBcOffset);
    private static final Color IR_PHI = new ThemeColor(Theme::getIrPhi);
    private static final Color IR_BINARY_OP = new ThemeColor(Theme::getIrBinaryOp);
    private static final Color IR_CONSTANT = new ThemeColor(Theme::getIrConstant);
    private static final Color IR_INVOKE = new ThemeColor(Theme::getIrInvoke);
    private static final Color IR_GET_FIELD = new ThemeColor(Theme::getIrGetField);
    private static final Color IR_NEW = new ThemeColor(Theme::getIrNew);
    private static final Color IR_CAST = new ThemeColor(Theme::getIrCast);
    private static final Color IR_SSA_VALUE = new ThemeColor(Theme::getIrSsaValue);
    private static final Color IR_TYPE = new ThemeColor(Theme::getIrType);
    private static final Color IR_BLOCK = new ThemeColor(Theme::getIrBlock);
    private static final Color IR_VALUE = new ThemeColor(Theme::getIrValue);
    private static final Color IR_OPERATOR = new ThemeColor(Theme::getIrOperator);
    private static final Color IR_CONTROL = new ThemeColor(Theme::getIrControl);

    private SyntaxColors()
    {
    }

    /** @return the Java source color for keywords */
    public static Color getJavaKeyword()
    {
        return JAVA_KEYWORD;
    }

    /** @return the Java source color for type names */
    public static Color getJavaType()
    {
        return JAVA_TYPE;
    }

    /** @return the Java source color for string literals */
    public static Color getJavaString()
    {
        return JAVA_STRING;
    }

    /** @return the Java source color for numeric literals */
    public static Color getJavaNumber()
    {
        return JAVA_NUMBER;
    }

    /** @return the Java source color for comments */
    public static Color getJavaComment()
    {
        return JAVA_COMMENT;
    }

    /** @return the Java source color for method names */
    public static Color getJavaMethod()
    {
        return JAVA_METHOD;
    }

    /** @return the Java source color for annotations */
    public static Color getJavaAnnotation()
    {
        return JAVA_ANNOTATION;
    }

    /** @return the Java source color for operators */
    public static Color getJavaOperator()
    {
        return JAVA_OPERATOR;
    }

    /** @return the Java source color for constants */
    public static Color getJavaConstant()
    {
        return JAVA_CONSTANT;
    }

    /** @return the bytecode color for load instructions */
    public static Color getBcLoad()
    {
        return BC_LOAD;
    }

    /** @return the bytecode color for store instructions */
    public static Color getBcStore()
    {
        return BC_STORE;
    }

    /** @return the bytecode color for invoke instructions */
    public static Color getBcInvoke()
    {
        return BC_INVOKE;
    }

    /** @return the bytecode color for field access instructions */
    public static Color getBcField()
    {
        return BC_FIELD;
    }

    /** @return the bytecode color for branch instructions */
    public static Color getBcBranch()
    {
        return BC_BRANCH;
    }

    /** @return the bytecode color for stack manipulation instructions */
    public static Color getBcStack()
    {
        return BC_STACK;
    }

    /** @return the bytecode color for constant-pushing instructions */
    public static Color getBcConst()
    {
        return BC_CONST;
    }

    /** @return the bytecode color for return instructions */
    public static Color getBcReturn()
    {
        return BC_RETURN;
    }

    /** @return the bytecode color for object and array creation instructions */
    public static Color getBcNew()
    {
        return BC_NEW;
    }

    /** @return the bytecode color for arithmetic instructions */
    public static Color getBcArithmetic()
    {
        return BC_ARITHMETIC;
    }

    /** @return the bytecode color for type check and cast instructions */
    public static Color getBcType()
    {
        return BC_TYPE;
    }

    /** @return the bytecode color for instruction offsets */
    public static Color getBcOffset()
    {
        return BC_OFFSET;
    }

    /** @return the IR color for phi instructions */
    public static Color getIrPhi()
    {
        return IR_PHI;
    }

    /** @return the IR color for binary operations */
    public static Color getIrBinaryOp()
    {
        return IR_BINARY_OP;
    }

    /** @return the IR color for constants */
    public static Color getIrConstant()
    {
        return IR_CONSTANT;
    }

    /** @return the IR color for invocations */
    public static Color getIrInvoke()
    {
        return IR_INVOKE;
    }

    /** @return the IR color for field reads */
    public static Color getIrGetField()
    {
        return IR_GET_FIELD;
    }

    /** @return the IR color for allocations */
    public static Color getIrNew()
    {
        return IR_NEW;
    }

    /** @return the IR color for casts */
    public static Color getIrCast()
    {
        return IR_CAST;
    }

    /** @return the IR color for SSA values */
    public static Color getIrSsaValue()
    {
        return IR_SSA_VALUE;
    }

    /** @return the IR color for types */
    public static Color getIrType()
    {
        return IR_TYPE;
    }

    /** @return the IR color for block labels */
    public static Color getIrBlock()
    {
        return IR_BLOCK;
    }

    /** @return the IR color for values */
    public static Color getIrValue()
    {
        return IR_VALUE;
    }

    /** @return the IR color for operators */
    public static Color getIrOperator()
    {
        return IR_OPERATOR;
    }

    /** @return the IR color for control-flow instructions */
    public static Color getIrControl()
    {
        return IR_CONTROL;
    }
}
