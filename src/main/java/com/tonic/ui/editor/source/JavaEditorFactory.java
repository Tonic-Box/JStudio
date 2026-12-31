package com.tonic.ui.editor.source;

import javax.swing.BorderFactory;

import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.SyntaxColors;
import com.tonic.ui.editor.view.CodeArea;
import com.tonic.ui.editor.view.CodeColors;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;
import org.fife.ui.rsyntaxtextarea.SyntaxScheme;
import org.fife.ui.rsyntaxtextarea.Token;
import org.fife.ui.rtextarea.RTextScrollPane;


/** Makes the editors for Java source, which all look the same. */
public final class JavaEditorFactory
{

    private JavaEditorFactory()
    {
    }

    /**
     * Creates a Java editor with JStudio's syntax style, font and editing options.
     *
     * @param editable whether the user can edit the text
     * @return the new editor
     */
    public static RSyntaxTextArea createEditor(boolean editable)
    {
        RSyntaxTextArea editor = new CodeArea();
        setUp(editor);
        editor.setCodeFoldingEnabled(true);
        editor.setEditable(editable);
        return editor;
    }

    /**
     * Gives a text area the syntax, font and colors of Java.
     *
     * @param editor the text area
     */
    static void setUp(RSyntaxTextArea editor)
    {
        editor.setSyntaxEditingStyle(SyntaxConstants.SYNTAX_STYLE_JAVA);
        editor.setAntiAliasingEnabled(true);
        editor.setFont(JStudioTheme.getCodeFont(13));
        CodeColors.apply(editor);
        colorTokens(editor.getSyntaxScheme());
    }

    /**
     * Wraps an editor in a borderless, line-numbered scroll pane.
     *
     * @param editor the editor to wrap
     * @return the scroll pane
     */
    public static RTextScrollPane createScrollPane(RSyntaxTextArea editor)
    {
        RTextScrollPane scrollPane = new RTextScrollPane(editor);
        scrollPane.setLineNumbersEnabled(true);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        CodeColors.apply(scrollPane);
        return scrollPane;
    }

    private static void colorTokens(SyntaxScheme scheme)
    {
        CodeColors.set(scheme, Token.RESERVED_WORD, SyntaxColors.getJavaKeyword());
        CodeColors.set(scheme, Token.RESERVED_WORD_2, SyntaxColors.getJavaKeyword());
        CodeColors.set(scheme, Token.DATA_TYPE, SyntaxColors.getJavaType());
        CodeColors.set(scheme, Token.LITERAL_STRING_DOUBLE_QUOTE, SyntaxColors.getJavaString());
        CodeColors.set(scheme, Token.LITERAL_CHAR, SyntaxColors.getJavaString());
        CodeColors.set(scheme, Token.LITERAL_NUMBER_DECIMAL_INT, SyntaxColors.getJavaNumber());
        CodeColors.set(scheme, Token.LITERAL_NUMBER_FLOAT, SyntaxColors.getJavaNumber());
        CodeColors.set(scheme, Token.LITERAL_NUMBER_HEXADECIMAL, SyntaxColors.getJavaNumber());
        CodeColors.set(scheme, Token.COMMENT_EOL, SyntaxColors.getJavaComment());
        CodeColors.set(scheme, Token.COMMENT_MULTILINE, SyntaxColors.getJavaComment());
        CodeColors.set(scheme, Token.COMMENT_DOCUMENTATION, SyntaxColors.getJavaComment());
        CodeColors.set(scheme, Token.COMMENT_KEYWORD, SyntaxColors.getJavaAnnotation());
        CodeColors.set(scheme, Token.FUNCTION, SyntaxColors.getJavaMethod());
        CodeColors.set(scheme, Token.OPERATOR, SyntaxColors.getJavaOperator());
        CodeColors.set(scheme, Token.ANNOTATION, SyntaxColors.getJavaAnnotation());
        CodeColors.set(scheme, Token.LITERAL_BOOLEAN, SyntaxColors.getJavaConstant());
        CodeColors.set(scheme, Token.SEPARATOR, JStudioTheme.getTextPrimary());
    }
}
