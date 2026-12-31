package com.tonic.ui.editor.resource;

import com.tonic.model.ResourceEntryModel;
import com.tonic.ui.editor.view.AbstractTextView;
import com.tonic.ui.editor.view.TextDocuments;
import org.fife.ui.rsyntaxtextarea.SyntaxConstants;

import java.awt.BorderLayout;
import java.nio.charset.StandardCharsets;

/** A read-only text view of a resource decoded as UTF-8, highlighted by file extension. */
public class TextResourceView extends AbstractTextView
{

    private final ResourceEntryModel resource;

    /**
     * Creates the view; the text is decoded on refresh.
     *
     * @param resource the resource to show
     */
    public TextResourceView(ResourceEntryModel resource)
    {
        super(detectSyntaxStyle(resource.getName()));
        this.resource = resource;
        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);
    }

    @Override
    protected void startLoading()
    {
        String style = textArea.getSyntaxEditingStyle();
        load("Reading the resource...", load ->
        {
            String text = new String(resource.getData(), StandardCharsets.UTF_8);
            return TextDocuments.create(TextDocuments.breakLongLines(text), style);
        }, this::showDocument);
    }

    private static String detectSyntaxStyle(String fileName)
    {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".xml") || lower.endsWith(".xsd") || lower.endsWith(".xsl"))
        {
            return SyntaxConstants.SYNTAX_STYLE_XML;
        }
        if (lower.endsWith(".json"))
        {
            return SyntaxConstants.SYNTAX_STYLE_JSON;
        }
        if (lower.endsWith(".html") || lower.endsWith(".htm"))
        {
            return SyntaxConstants.SYNTAX_STYLE_HTML;
        }
        if (lower.endsWith(".css"))
        {
            return SyntaxConstants.SYNTAX_STYLE_CSS;
        }
        if (lower.endsWith(".js"))
        {
            return SyntaxConstants.SYNTAX_STYLE_JAVASCRIPT;
        }
        if (lower.endsWith(".properties"))
        {
            return SyntaxConstants.SYNTAX_STYLE_PROPERTIES_FILE;
        }
        if (lower.endsWith(".yaml") || lower.endsWith(".yml"))
        {
            return SyntaxConstants.SYNTAX_STYLE_YAML;
        }
        if (lower.endsWith(".md"))
        {
            return SyntaxConstants.SYNTAX_STYLE_MARKDOWN;
        }
        if (lower.endsWith(".sh") || lower.endsWith(".bat"))
        {
            return SyntaxConstants.SYNTAX_STYLE_UNIX_SHELL;
        }
        if (lower.endsWith(".sql"))
        {
            return SyntaxConstants.SYNTAX_STYLE_SQL;
        }
        return SyntaxConstants.SYNTAX_STYLE_NONE;
    }
}
