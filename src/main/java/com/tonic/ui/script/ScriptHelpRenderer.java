package com.tonic.ui.script;

import com.tonic.script.run.ScriptLanguage;
import com.tonic.ui.editor.source.JavaEditorFactory;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.util.Html;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.Token;

/** Turns the Markdown of the script reference into HTML a text pane can show, with the code colored as in the editor. */
final class ScriptHelpRenderer
{

    private static final Pattern BLOCK = Pattern.compile("(?ms)^```(\\w+)\\n(.*?)\\n```$|^[^\\n]+(?:\\n[^\\n]+)*");
    private static final Pattern INLINE_CODE = Pattern.compile("`([^`]+)`");

    private final RSyntaxTextArea editor = JavaEditorFactory.createEditor(false);

    /**
     * Renders a page in the colors of the current theme.
     *
     * @param markdown the page
     * @return the HTML document
     */
    String render(String markdown)
    {
        StringBuilder html = new StringBuilder("<html><head><style>").append(style()).append("</style></head><body>");
        Matcher block = BLOCK.matcher(markdown);
        while (block.find())
        {
            html.append(block.group(1) != null ? code(block.group(1), block.group(2)) : text(block.group()));
        }
        return html.append("</body></html>").toString();
    }

    private static String style()
    {
        String code = "font-family: '" + JStudioTheme.getCodeFont(12).getFamily() + "'; ";
        String accent = "color: " + Html.color(JStudioTheme.getAccent()) + "; ";
        return "body { margin: 12px; color: " + Html.color(JStudioTheme.getTextPrimary()) + "; } h1 { " + accent + "font-size: 150%; } h2 { " + accent + "font-size: 120%; } code { " + code + "} pre { " + code + "margin: 8px 0px; padding: 8px; background-color: " + Html.color(JStudioTheme.getBgTertiary()) + "; } td, th { text-align: left; vertical-align: top; padding: 3px 12px 3px 0px; }";
    }

    private static String text(String block)
    {
        if (block.startsWith("## "))
        {
            return "<h2>" + inline(block.substring(3)) + "</h2>";
        }
        if (block.startsWith("# "))
        {
            return "<h1>" + inline(block.substring(2)) + "</h1>";
        }
        if (block.startsWith("- "))
        {
            return Arrays.stream(block.substring(2).split("\n- ")).map(item -> "<li>" + inline(item) + "</li>").collect(Collectors.joining("", "<ul>", "</ul>"));
        }
        return block.startsWith("|") ? table(block.split("\n")) : "<p>" + inline(block) + "</p>";
    }

    private static String table(String[] rows)
    {
        StringBuilder html = new StringBuilder("<table>").append(row(rows[0], "th"));
        Arrays.stream(rows).skip(2).forEach(row -> html.append(row(row, "td")));
        return html.append("</table>").toString();
    }

    private static String row(String row, String cell)
    {
        return Arrays.stream(row.substring(1, row.length() - 1).split("\\|")).map(text -> "<" + cell + ">" + inline(text.trim()) + "</" + cell + ">").collect(Collectors.joining("", "<tr>", "</tr>"));
    }

    private static String inline(String text)
    {
        return INLINE_CODE.matcher(Html.escape(text)).replaceAll("<code>$1</code>");
    }

    private String code(String language, String source)
    {
        editor.setSyntaxEditingStyle(ScriptSyntax.styleOf("groovy".equals(language) ? ScriptLanguage.GROOVY : ScriptLanguage.JSTUDIO));
        editor.setText(source);
        RSyntaxDocument document = (RSyntaxDocument) editor.getDocument();
        StringBuilder html = new StringBuilder("<pre>");
        for (int line = 0; line < editor.getLineCount(); line++)
        {
            for (Token token = document.getTokenListForLine(line); token != null && token.isPaintable(); token = token.getNextToken())
            {
                html.append("<font color=\"").append(Html.color(editor.getForegroundForToken(token))).append("\">").append(Html.escape(token.getLexeme())).append("</font>");
            }
            html.append(line < editor.getLineCount() - 1 ? "\n" : "");
        }
        return html.append("</pre>").toString();
    }
}
