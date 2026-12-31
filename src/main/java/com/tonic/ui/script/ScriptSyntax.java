package com.tonic.ui.script;

import com.tonic.script.run.ScriptLanguage;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

/** How the script languages are colored. */
final class ScriptSyntax
{

    private ScriptSyntax()
    {
    }

    static String styleOf(ScriptLanguage language)
    {
        return language == ScriptLanguage.GROOVY ? SyntaxConstants.SYNTAX_STYLE_GROOVY : SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT;
    }
}
